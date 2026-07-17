package com.feng.suixinji.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class GeneratedImage(
    val remoteUrl: String? = null,
    val base64Data: String? = null,
    val revisedPrompt: String? = null,
)

/** 单次对话的生成选项。 */
data class ChatOptions(
    /** null means use the resolved model profile's documented default. */
    val thinking: Boolean? = null,
    val effortId: String? = null,
)

/** 请求失败的结构化分类，便于 UI 区分处理（而不是只有一句原始报错）。 */
class AiRequestException(
    val kind: Kind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Kind { UNAUTHORIZED, RATE_LIMITED, NOT_FOUND, SERVER, TLS, TIMEOUT, NETWORK, CANCELLED, UNKNOWN }
}

/**
 * BYOK 模型网关。密钥只在构建请求时从 Android Keystore 解密，既不缓存也不写日志。
 * 流式请求使用共享连接池和合规 SSE framing；回调运行在 IO 线程，调用方不得阻塞它。
 */
object ModelAiClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()

    // 直连客户端：当系统/WiFi 代理连不上、而端点本身可直连时的兜底。
    private val directClient by lazy {
        httpClient.newBuilder().proxy(java.net.Proxy.NO_PROXY).build()
    }

    /** 当前网络是否为该端点配置了非直连代理（如 WiFi 里的 Clash 代理）。 */
    private fun proxyConfigured(endpoint: String): Boolean = runCatching {
        java.net.ProxySelector.getDefault()
            ?.select(URI(endpoint))
            ?.any { it.type() != java.net.Proxy.Type.DIRECT } == true
    }.getOrDefault(false)

    suspend fun transformStream(
        context: Context,
        action: String,
        selectedText: String,
        onDelta: suspend (String) -> Unit,
    ): Result<String> {
        val instruction = when (action) {
            "改写" -> "改写所选内容，保持原意，表达更清晰自然。只输出改写后的正文，不要解释。"
            "补全" -> "根据所选内容续写一小段自然衔接的笔记。只输出新增内容，不要重复原文，不要解释。"
            else -> "把所选内容视为用户的问题或材料，给出准确、简洁且可直接放入笔记的回答。"
        }
        return streamChat(context, instruction, selectedText, onDelta = onDelta)
    }

    suspend fun streamChat(
        context: Context,
        systemPrompt: String,
        userPrompt: String,
        options: ChatOptions = ChatOptions(),
        onReasoning: suspend (String) -> Unit = {},
        onDelta: suspend (String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (config, apiKey) = requireConfigured(context, AiCapability.CHAT)
            require(userPrompt.isNotBlank()) { "请输入问题或先选择笔记内容" }
            when (config.protocol) {
                AiProtocol.OPENAI_COMPATIBLE ->
                    streamOpenAi(config, apiKey, systemPrompt, userPrompt, options, onReasoning, onDelta)
                AiProtocol.ANTHROPIC_MESSAGES ->
                    streamAnthropic(config, apiKey, systemPrompt, userPrompt, options, onReasoning, onDelta)
            }.trim()
        }.recoverCatching { throw classify(it) }
    }

    /**
     * Executes one native tool-capable model turn. Callers continue the agent loop by appending
     * [AiAgentTurnResult.assistantMessage] and one TOOL message containing matching ToolResult
     * blocks, then invoking this method again. No tool is executed by this network layer.
     *
     * [onTextDelta] streams assistant text deltas from this turn as they arrive. Callers that
     * only care about the final answer (no interleaved tool loop) typically leave it empty; an
     * agent loop that wants the user to see partial text in every intermediate turn should pass
     * the same sink used for the final answer.
     */
    suspend fun executeAgentTurn(
        context: Context,
        systemPrompt: String,
        messages: List<AiAgentMessage>,
        tools: List<AiToolDefinition>,
        options: ChatOptions = ChatOptions(),
        requireTool: Boolean = false,
        onReasoning: suspend (String) -> Unit = {},
        onTextDelta: suspend (String) -> Unit = {},
    ): Result<AiAgentTurnResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(messages.isNotEmpty()) { "Agent 对话不能为空" }
            require(!requireTool || tools.isNotEmpty()) { "要求调用工具时至少要提供一个工具" }
            AiAgentProtocolCodec.validateTools(tools)
            val (config, apiKey) = requireConfigured(context, AiCapability.CHAT)
            val turn = when (config.protocol) {
                AiProtocol.OPENAI_COMPATIBLE -> streamOpenAiAgentTurn(
                    config = config,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    tools = tools,
                    options = options,
                    requireTool = requireTool,
                    onReasoning = onReasoning,
                    onTextDelta = onTextDelta,
                )

                AiProtocol.ANTHROPIC_MESSAGES -> streamAnthropicAgentTurn(
                    config = config,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    tools = tools,
                    options = options,
                    requireTool = requireTool,
                    onReasoning = onReasoning,
                    onTextDelta = onTextDelta,
                )
            }
            if (requireTool) {
                require(turn.toolCalls.isNotEmpty()) { "模型没有按要求调用工具" }
            }
            turn
        }.recoverCatching { throw classify(it) }
    }

    /**
     * Streams a final answer with tools disabled. This is intentionally separate from
     * [executeAgentTurn], so intermediate tool-selection turns never leak preamble text into the
     * final Markdown response.
     */
    suspend fun streamAgentAnswer(
        context: Context,
        systemPrompt: String,
        messages: List<AiAgentMessage>,
        options: ChatOptions = ChatOptions(),
        onReasoning: suspend (String) -> Unit = {},
        onDelta: suspend (String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(messages.isNotEmpty()) { "Agent 对话不能为空" }
            val (config, apiKey) = requireConfigured(context, AiCapability.CHAT)
            val turn = when (config.protocol) {
                AiProtocol.OPENAI_COMPATIBLE -> streamOpenAiAgentTurn(
                    config = config,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    tools = emptyList(),
                    options = options,
                    requireTool = false,
                    onReasoning = onReasoning,
                    onTextDelta = onDelta,
                )

                AiProtocol.ANTHROPIC_MESSAGES -> streamAnthropicAgentTurn(
                    config = config,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    messages = messages,
                    tools = emptyList(),
                    options = options,
                    requireTool = false,
                    onReasoning = onReasoning,
                    onTextDelta = onDelta,
                )
            }
            turn.text.trim()
        }.recoverCatching { throw classify(it) }
    }

    suspend fun generateImage(context: Context, prompt: String): Result<List<GeneratedImage>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(prompt.isNotBlank()) { "请输入生图描述" }
                val (config, apiKey) = requireConfigured(context, AiCapability.IMAGE)
                require(config.protocol == AiProtocol.OPENAI_COMPATIBLE) {
                    "Anthropic Messages 协议没有标准生图接口，请选择 OpenAI 兼容服务"
                }
                val payload = JSONObject()
                    .put("model", config.model)
                    .put("prompt", prompt)
                    .put("n", 1)
                val response = postJson(config, apiKey, payload)
                val data = response.optJSONArray("data") ?: JSONArray()
                buildList {
                    for (index in 0 until data.length()) {
                        val item = data.optJSONObject(index) ?: continue
                        val url = item.optString("url").takeIf { it.isNotBlank() }
                        val base64 = item.optString("b64_json").takeIf { it.isNotBlank() }
                        if (url != null || base64 != null) {
                            add(GeneratedImage(url, base64, item.optString("revised_prompt").takeIf { it.isNotBlank() }))
                        }
                    }
                }.also { require(it.isNotEmpty()) { "生图服务没有返回可用图片" } }
            }
        }

    suspend fun createEmbedding(context: Context, input: String): Result<List<Float>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(input.isNotBlank()) { "向量输入不能为空" }
                val (config, apiKey) = requireConfigured(context, AiCapability.EMBEDDING)
                require(config.protocol == AiProtocol.OPENAI_COMPATIBLE) {
                    "Anthropic Messages 协议没有标准 Embedding 接口，请选择 OpenAI 兼容服务"
                }
                val payload = JSONObject().put("model", config.model).put("input", input)
                val response = postJson(config, apiKey, payload)
                val vector = response.optJSONArray("data")
                    ?.optJSONObject(0)
                    ?.optJSONArray("embedding")
                    ?: error("向量服务没有返回 embedding")
                List(vector.length()) { index -> vector.optDouble(index).toFloat() }
            }
        }

    private suspend fun streamOpenAi(
        config: AiEndpointConfig,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        options: ChatOptions,
        onReasoning: suspend (String) -> Unit,
        onDelta: suspend (String) -> Unit,
    ): String {
        val payload = JSONObject()
            .put("model", config.model)
            .put("stream", true)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt)),
            )
        applyOpenAiReasoning(payload, config, options)
        return execute(config, apiKey, payload, stream = true) { response ->
            val complete = StringBuilder()
            SseDecoder.read(response.body.source()) { event ->
                val data = event.data.trim()
                if (data.isEmpty()) return@read true
                if (data == "[DONE]") return@read false
                val json = JSONObject(data)
                json.optJSONObject("error")?.let { error ->
                    throw IllegalStateException(error.optString("message").ifBlank { "模型流返回错误" })
                }
                val deltaObj = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                // 思考增量：DeepSeek/阶跃/Qwen 用 reasoning_content，OpenRouter 等用 reasoning。
                val reasoning = deltaObj?.opt("reasoning_content").asTextContent()
                    .ifEmpty { deltaObj?.opt("reasoning").asTextContent() }
                if (reasoning.isNotEmpty()) onReasoning(reasoning)
                val delta = deltaObj?.opt("content").asTextContent()
                if (delta.isNotEmpty()) {
                    complete.append(delta)
                    onDelta(delta)
                }
                true
            }
            complete.toString()
        }
    }

    private suspend fun streamOpenAiAgentTurn(
        config: AiEndpointConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiAgentMessage>,
        tools: List<AiToolDefinition>,
        options: ChatOptions,
        requireTool: Boolean,
        onReasoning: suspend (String) -> Unit,
        onTextDelta: suspend (String) -> Unit = {},
    ): AiAgentTurnResult {
        val payload = JSONObject()
            .put("model", config.model)
            .put("stream", true)
            .put("messages", AiAgentProtocolCodec.openAiMessages(systemPrompt, messages))
        if (tools.isNotEmpty()) {
            payload.put("tools", AiAgentProtocolCodec.openAiTools(tools))
            payload.put("tool_choice", if (requireTool) "required" else "auto")
        }
        applyOpenAiReasoning(payload, config, options)
        return execute(config, apiKey, payload, stream = true) { response ->
            val accumulator = OpenAiAgentStreamAccumulator()
            SseDecoder.read(response.body.source()) { event ->
                val data = event.data.trim()
                if (data.isEmpty()) return@read true
                if (data == "[DONE]") return@read false
                val json = JSONObject(data)
                json.optJSONObject("error")?.let { error ->
                    throw IllegalStateException(error.optString("message").ifBlank { "模型流返回错误" })
                }
                val reasoningDelta = accumulator.accept(json)
                if (reasoningDelta.isNotEmpty()) onReasoning(reasoningDelta)
                val textDelta = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("delta")
                    ?.opt("content")
                    .asTextContent()
                if (textDelta.isNotEmpty()) onTextDelta(textDelta)
                true
            }
            accumulator.build()
        }
    }

    private suspend fun streamAnthropic(
        config: AiEndpointConfig,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        options: ChatOptions,
        onReasoning: suspend (String) -> Unit,
        onDelta: suspend (String) -> Unit,
    ): String {
        val profile = ModelReasoningProfiles.resolve(config)
        val selection = profile.normalize(options.thinking ?: profile.defaultEnabled, options.effortId)
        val selectedBudget = profile.efforts
            .firstOrNull { it.id == selection.effortId }
            ?.budgetTokens
        // 手动思考预算必须严格小于 max_tokens；adaptive thinking 也预留足够回答空间。
        val maxTokens = when {
            selection.enabled && selectedBudget != null -> selectedBudget + 4_096
            selection.enabled && profile.wireFormat == ReasoningWireFormat.ANTHROPIC_ADAPTIVE -> 16_384
            else -> 4_096
        }
        val payload = JSONObject()
            .put("model", config.model)
            .put("max_tokens", maxTokens)
            .put("stream", true)
            .put("system", systemPrompt)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", userPrompt)))
        when (profile.wireFormat) {
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE -> {
                payload.put(
                    "thinking",
                    JSONObject().put("type", if (selection.enabled) "adaptive" else "disabled"),
                )
                if (selection.enabled && selection.effortId != null) {
                    payload.put("output_config", JSONObject().put("effort", selection.effortId))
                }
            }
            ReasoningWireFormat.ANTHROPIC_MANUAL_BUDGET -> {
                if (selection.enabled && selectedBudget != null) {
                    payload.put(
                        "thinking",
                        JSONObject().put("type", "enabled").put("budget_tokens", selectedBudget),
                    )
                }
            }
            else -> Unit
        }
        return execute(config, apiKey, payload, stream = true) { response ->
            val complete = StringBuilder()
            SseDecoder.read(response.body.source()) { event ->
                val data = event.data.trim()
                if (data.isEmpty()) return@read true
                if (data == "[DONE]") return@read false
                val json = JSONObject(data)
                when (json.optString("type").ifBlank { event.type }) {
                    "content_block_delta" -> {
                        val deltaObj = json.optJSONObject("delta")
                        when (deltaObj?.optString("type")) {
                            "thinking_delta" -> deltaObj.optString("thinking").takeIf { it.isNotEmpty() }?.let { onReasoning(it) }
                            else -> deltaObj?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
                                complete.append(it)
                                onDelta(it)
                            }
                        }
                    }
                    "error" -> {
                        val message = json.optJSONObject("error")?.optString("message").orEmpty()
                        throw IllegalStateException(message.ifBlank { "模型流返回错误" })
                    }
                    "message_stop" -> return@read false
                }
                true
            }
            complete.toString()
        }
    }

    private suspend fun streamAnthropicAgentTurn(
        config: AiEndpointConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<AiAgentMessage>,
        tools: List<AiToolDefinition>,
        options: ChatOptions,
        requireTool: Boolean,
        onReasoning: suspend (String) -> Unit,
        onTextDelta: suspend (String) -> Unit = {},
    ): AiAgentTurnResult {
        val profile = ModelReasoningProfiles.resolve(config)
        val selection = profile.normalize(options.thinking ?: profile.defaultEnabled, options.effortId)
        val selectedBudget = profile.efforts
            .firstOrNull { it.id == selection.effortId }
            ?.budgetTokens
        val maxTokens = when {
            selection.enabled && selectedBudget != null -> selectedBudget + 4_096
            selection.enabled && profile.wireFormat == ReasoningWireFormat.ANTHROPIC_ADAPTIVE -> 16_384
            else -> 4_096
        }
        val payload = JSONObject()
            .put("model", config.model)
            .put("max_tokens", maxTokens)
            .put("stream", true)
            .put("system", systemPrompt)
            .put("messages", AiAgentProtocolCodec.anthropicMessages(messages))
        when (profile.wireFormat) {
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE -> {
                payload.put(
                    "thinking",
                    JSONObject().put("type", if (selection.enabled) "adaptive" else "disabled"),
                )
                if (selection.enabled && selection.effortId != null) {
                    payload.put("output_config", JSONObject().put("effort", selection.effortId))
                }
            }

            ReasoningWireFormat.ANTHROPIC_MANUAL_BUDGET -> {
                if (selection.enabled && selectedBudget != null) {
                    payload.put(
                        "thinking",
                        JSONObject().put("type", "enabled").put("budget_tokens", selectedBudget),
                    )
                }
            }

            else -> Unit
        }
        if (tools.isNotEmpty()) {
            payload.put("tools", AiAgentProtocolCodec.anthropicTools(tools))
            if (requireTool) {
                require(!selection.enabled) {
                    "Anthropic 扩展思考与强制工具调用不兼容；请关闭思考或使用自动工具选择"
                }
                payload.put("tool_choice", JSONObject().put("type", "any"))
            } else {
                payload.put("tool_choice", JSONObject().put("type", "auto"))
            }
        }
        return execute(config, apiKey, payload, stream = true) { response ->
            val accumulator = AnthropicAgentStreamAccumulator()
            SseDecoder.read(response.body.source()) { event ->
                val data = event.data.trim()
                if (data.isEmpty()) return@read true
                if (data == "[DONE]") return@read false
                val json = JSONObject(data)
                val type = json.optString("type").ifBlank { event.type }
                if (type == "error") {
                    val message = json.optJSONObject("error")?.optString("message").orEmpty()
                    throw IllegalStateException(message.ifBlank { "模型流返回错误" })
                }
                val reasoningDelta = accumulator.accept(event.type, json)
                if (reasoningDelta.isNotEmpty()) onReasoning(reasoningDelta)
                if (type == "content_block_delta") {
                    val delta = json.optJSONObject("delta")
                    if (delta?.optString("type") == "text_delta") {
                        delta.optString("text").takeIf { it.isNotEmpty() }?.let { onTextDelta(it) }
                    }
                }
                type != "message_stop"
            }
            accumulator.build()
        }
    }

    /**
     * 推理参数由具体模型档案决定，而不是由“OpenAI 兼容”这个协议标签猜测。
     * UNKNOWN/UNSUPPORTED 会落到 NONE，因而不会向自定义接口发送未经声明的字段。
     */
    private fun applyOpenAiReasoning(
        payload: JSONObject,
        config: AiEndpointConfig,
        options: ChatOptions,
    ) {
        val parameters = ReasoningRequestEncoder.encode(config, options)
        parameters.reasoningEffort?.let { payload.put("reasoning_effort", it) }
        parameters.openRouter?.let { openRouter ->
            val reasoning = JSONObject().put("enabled", openRouter.enabled)
            openRouter.effort?.let { reasoning.put("effort", it) }
            payload.put("reasoning", reasoning)
        }
        parameters.thinkingType?.let { type ->
            payload.put("thinking", JSONObject().put("type", type))
        }
        parameters.qwenEnabled?.let { payload.put("enable_thinking", it) }
        parameters.qwenBudget?.let { payload.put("thinking_budget", it) }
    }

    private suspend fun postJson(
        config: AiEndpointConfig,
        apiKey: String,
        payload: JSONObject,
    ): JSONObject = execute(config, apiKey, payload, stream = false) { response ->
        JSONObject(response.body.string())
    }

    private fun buildRequest(
        config: AiEndpointConfig,
        apiKey: String,
        payload: JSONObject,
        stream: Boolean,
    ): Request = Request.Builder()
        .url(config.endpoint)
        .post(payload.toString().toRequestBody(jsonMediaType))
        .header("Accept", if (stream) "text/event-stream" else "application/json")
        .apply {
            when (config.protocol) {
                AiProtocol.OPENAI_COMPATIBLE -> header("Authorization", "Bearer $apiKey")
                AiProtocol.ANTHROPIC_MESSAGES -> {
                    header("x-api-key", apiKey)
                    header("anthropic-version", "2023-06-01")
                }
            }
        }
        .build()

    private suspend inline fun <T> execute(
        config: AiEndpointConfig,
        apiKey: String,
        payload: JSONObject,
        stream: Boolean,
        crossinline block: suspend (Response) -> T,
    ): T {
        val request = buildRequest(config, apiKey, payload, stream)
        // 协程取消时立刻取消底层 OkHttp 调用，避免用户关闭回答后请求还在占网甚至计费。
        val proxied = httpClient.newCall(request)
        val direct = directClient.newCall(request)
        val cancelHandle = coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion {
            if (it != null) { proxied.cancel(); direct.cancel() }
        }
        try {
            // 先按系统代理连接；仅在“连接阶段”失败且确有代理时，直连重试一次。
            // 只在建连抛异常时回退，流式读取中途失败不重试，避免重复输出。
            val response = try {
                proxied.execute()
            } catch (connectError: java.io.IOException) {
                if (proxyConfigured(config.endpoint)) direct.execute() else throw connectError
            }
            return response.use { active ->
                if (!active.isSuccessful) {
                    val responseText = active.body.string().take(MAX_ERROR_BODY_CHARS)
                    val serverMessage = runCatching {
                        val json = JSONObject(responseText)
                        json.optJSONObject("error")?.optString("message") ?: json.optString("message")
                    }.getOrNull().orEmpty().replace(apiKey, "••••").take(400)
                    throw httpError(active.code, serverMessage)
                }
                block(active)
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    /** 按 HTTP 状态码分类错误，附带服务端原文（若有）。 */
    private fun httpError(code: Int, serverMessage: String): AiRequestException {
        val kind = when (code) {
            401, 403 -> AiRequestException.Kind.UNAUTHORIZED
            404 -> AiRequestException.Kind.NOT_FOUND
            429 -> AiRequestException.Kind.RATE_LIMITED
            in 500..599 -> AiRequestException.Kind.SERVER
            else -> AiRequestException.Kind.UNKNOWN
        }
        val prefix = when (kind) {
            AiRequestException.Kind.UNAUTHORIZED -> "API Key 无效或无权限（$code）"
            AiRequestException.Kind.NOT_FOUND -> "接口路径或模型不存在（$code）"
            AiRequestException.Kind.RATE_LIMITED -> "请求过于频繁或额度不足（$code）"
            AiRequestException.Kind.SERVER -> "模型服务异常（$code）"
            else -> "模型服务请求失败（$code）"
        }
        return AiRequestException(kind, if (serverMessage.isBlank()) prefix else "$prefix：$serverMessage")
    }

    /** 把底层异常统一归类，便于 UI 呈现明确原因。 */
    private fun classify(error: Throwable): Throwable = when (error) {
        is AiRequestException -> error
        is kotlinx.coroutines.CancellationException -> error
        is javax.net.ssl.SSLException ->
            AiRequestException(AiRequestException.Kind.TLS, "安全连接失败（TLS），请检查地址或证书", error)
        is java.net.SocketTimeoutException ->
            AiRequestException(AiRequestException.Kind.TIMEOUT, "连接超时，请检查网络或代理", error)
        is java.net.UnknownHostException ->
            AiRequestException(AiRequestException.Kind.NETWORK, "无法解析服务器地址，请检查网络", error)
        is java.io.IOException ->
            AiRequestException(AiRequestException.Kind.NETWORK, error.message ?: "网络连接失败", error)
        is IllegalStateException ->
            AiRequestException(AiRequestException.Kind.SERVER, error.message ?: "模型返回错误", error)
        else -> AiRequestException(AiRequestException.Kind.UNKNOWN, error.message ?: "请求失败", error)
    }

    private fun requireConfigured(context: Context, capability: AiCapability): Pair<AiEndpointConfig, String> {
        val config = ModelProviderSettingsStore.load(context)[capability]
        require(config.enabled) { "${capability.title}已停用" }
        require(config.endpoint.startsWith("https://")) { "请在设置中填写安全的 HTTPS 模型地址" }
        require(runCatching { URI(config.endpoint).toURL() }.isSuccess) { "模型地址格式不正确" }
        require(config.model.isNotBlank()) { "请在设置中填写${capability.title}的模型 ID" }
        val key = ModelProviderSettingsStore.readApiKey(context, config)
        require(!key.isNullOrBlank()) { "请先在头像设置中保存${capability.title}的 API Key" }
        return config to key
    }

    private fun Any?.asTextContent(): String = when (this) {
        is String -> this
        is JSONArray -> buildString {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                if (item.optString("type") == "text") append(item.optString("text"))
            }
        }
        else -> ""
    }

    private const val MAX_ERROR_BODY_CHARS = 16_384
}
