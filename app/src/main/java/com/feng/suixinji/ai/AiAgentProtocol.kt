package com.feng.suixinji.ai

import org.json.JSONArray
import org.json.JSONObject

/** A protocol-neutral message role used by the local agent loop. */
enum class AiAgentRole {
    USER,
    ASSISTANT,
    TOOL,
}

/**
 * Protocol-neutral message blocks. Anthropic thinking blocks deliberately retain their
 * opaque signature/data because the Messages API requires them to be returned unchanged
 * when a tool result continues the same assistant turn.
 */
sealed interface AiAgentBlock {
    data class Text(val text: String) : AiAgentBlock

    /** Reasoning text exposed by OpenAI-compatible gateways such as DeepSeek. */
    data class OpenAiReasoning(val text: String) : AiAgentBlock

    data class AnthropicThinking(
        val thinking: String,
        val signature: String,
    ) : AiAgentBlock

    data class AnthropicRedactedThinking(val data: String) : AiAgentBlock

    data class ToolUse(val call: AiToolCall) : AiAgentBlock

    data class ToolResult(
        val toolCallId: String,
        val content: String,
        val isError: Boolean = false,
    ) : AiAgentBlock
}

data class AiAgentMessage(
    val role: AiAgentRole,
    val blocks: List<AiAgentBlock>,
) {
    companion object {
        fun user(text: String): AiAgentMessage = AiAgentMessage(
            role = AiAgentRole.USER,
            blocks = listOf(AiAgentBlock.Text(text)),
        )

        fun assistant(text: String): AiAgentMessage = AiAgentMessage(
            role = AiAgentRole.ASSISTANT,
            blocks = listOf(AiAgentBlock.Text(text)),
        )

        fun toolResults(results: List<AiAgentBlock.ToolResult>): AiAgentMessage = AiAgentMessage(
            role = AiAgentRole.TOOL,
            blocks = results,
        )

        fun toolOutputs(outputs: List<Pair<AiToolCall, AiToolOutput>>): AiAgentMessage = toolResults(
            outputs.map { (call, output) ->
                AiAgentBlock.ToolResult(call.id, output.content, output.isError)
            },
        )
    }
}

/** A client-side function tool advertised to either supported chat protocol. */
data class AiToolDefinition(
    val name: String,
    val description: String,
    /** JSON Schema object serialized as JSON. */
    val parametersJson: String,
    /** Null avoids sending a field that some compatible gateways do not implement. */
    val strict: Boolean? = null,
)

/** A tool request emitted by the model. [argumentsJson] is always the accumulated raw JSON. */
data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

/** The local tool runtime returns this; the protocol layer binds it to the original call ID. */
data class AiToolOutput(
    val content: String,
    val isError: Boolean = false,
)

fun interface AiLocalToolExecutor {
    suspend fun execute(call: AiToolCall): AiToolOutput
}

data class AiAgentTurnResult(
    val assistantMessage: AiAgentMessage,
    val textDeltas: List<String>,
    val toolCalls: List<AiToolCall>,
    val stopReason: String?,
) {
    val text: String = textDeltas.joinToString(separator = "")
}

/** Pure JSON codecs and streaming accumulators, kept Android-free for JVM tests. */
internal object AiAgentProtocolCodec {
    private val toolNamePattern = Regex("^[A-Za-z0-9_-]{1,64}$")

    fun validateTools(tools: List<AiToolDefinition>) {
        val names = HashSet<String>()
        tools.forEach { tool ->
            require(toolNamePattern.matches(tool.name)) {
                "工具名称只能包含字母、数字、下划线或短横线，且不能超过 64 个字符"
            }
            require(names.add(tool.name)) { "工具名称重复：${tool.name}" }
            parseObject(tool.parametersJson, "工具 ${tool.name} 的参数 Schema 不是 JSON 对象")
        }
    }

    fun isJsonObject(value: String): Boolean = runCatching { JSONObject(value) }.isSuccess

    fun openAiMessages(
        systemPrompt: String,
        messages: List<AiAgentMessage>,
    ): JSONArray = JSONArray().apply {
        if (systemPrompt.isNotBlank()) {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.forEach { message ->
            when (message.role) {
                AiAgentRole.USER -> put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", message.textContent()),
                )

                AiAgentRole.ASSISTANT -> {
                    val calls = message.blocks.filterIsInstance<AiAgentBlock.ToolUse>()
                    val text = message.textContent()
                    val encoded = JSONObject().put("role", "assistant")
                    if (text.isNotEmpty()) encoded.put("content", text)
                    else if (calls.isNotEmpty()) encoded.put("content", JSONObject.NULL)
                    message.blocks.filterIsInstance<AiAgentBlock.OpenAiReasoning>()
                        .joinToString(separator = "") { it.text }
                        .takeIf { it.isNotEmpty() }
                        ?.let { encoded.put("reasoning_content", it) }
                    if (calls.isNotEmpty()) {
                        encoded.put(
                            "tool_calls",
                            JSONArray().apply {
                                calls.forEach { block ->
                                    put(
                                        JSONObject()
                                            .put("id", block.call.id)
                                            .put("type", "function")
                                            .put(
                                                "function",
                                                JSONObject()
                                                    .put("name", block.call.name)
                                                    .put("arguments", block.call.argumentsJson),
                                            ),
                                    )
                                }
                            },
                        )
                    }
                    put(encoded)
                }

                AiAgentRole.TOOL -> message.blocks
                    .filterIsInstance<AiAgentBlock.ToolResult>()
                    .forEach { result ->
                        put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", result.toolCallId)
                                .put("content", result.content),
                        )
                    }
            }
        }
    }

    fun anthropicMessages(messages: List<AiAgentMessage>): JSONArray = JSONArray().apply {
        messages.forEach { message ->
            when (message.role) {
                AiAgentRole.USER -> put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "content",
                            JSONArray().apply {
                                message.blocks.filterIsInstance<AiAgentBlock.Text>().forEach { block ->
                                    put(JSONObject().put("type", "text").put("text", block.text))
                                }
                            },
                        ),
                )

                AiAgentRole.ASSISTANT -> put(
                    JSONObject()
                        .put("role", "assistant")
                        .put(
                            "content",
                            JSONArray().apply {
                                message.blocks.forEach { block ->
                                    when (block) {
                                        is AiAgentBlock.Text -> put(
                                            JSONObject().put("type", "text").put("text", block.text),
                                        )

                                        is AiAgentBlock.AnthropicThinking -> {
                                            require(block.signature.isNotBlank()) {
                                                "Anthropic thinking 块缺少必须原样回传的 signature"
                                            }
                                            put(
                                                JSONObject()
                                                    .put("type", "thinking")
                                                    .put("thinking", block.thinking)
                                                    .put("signature", block.signature),
                                            )
                                        }

                                        is AiAgentBlock.AnthropicRedactedThinking -> {
                                            require(block.data.isNotBlank()) {
                                                "Anthropic redacted_thinking 块缺少加密 data"
                                            }
                                            put(
                                                JSONObject()
                                                    .put("type", "redacted_thinking")
                                                    .put("data", block.data),
                                            )
                                        }

                                        is AiAgentBlock.ToolUse -> put(
                                            JSONObject()
                                                .put("type", "tool_use")
                                                .put("id", block.call.id)
                                                .put("name", block.call.name)
                                                .put(
                                                    "input",
                                                    parseObject(
                                                        block.call.argumentsJson,
                                                        "工具 ${block.call.name} 的参数不是 JSON 对象",
                                                    ),
                                                ),
                                        )

                                        // These blocks belong to another wire protocol/role.
                                        is AiAgentBlock.OpenAiReasoning,
                                        is AiAgentBlock.ToolResult,
                                        -> Unit
                                    }
                                }
                            },
                        ),
                )

                AiAgentRole.TOOL -> put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "content",
                            JSONArray().apply {
                                message.blocks.filterIsInstance<AiAgentBlock.ToolResult>().forEach { result ->
                                    put(
                                        JSONObject()
                                            .put("type", "tool_result")
                                            .put("tool_use_id", result.toolCallId)
                                            .put("content", result.content)
                                            .put("is_error", result.isError),
                                    )
                                }
                            },
                        ),
                )
            }
        }
    }

    fun openAiTools(tools: List<AiToolDefinition>): JSONArray = JSONArray().apply {
        tools.forEach { tool ->
            val function = JSONObject()
                .put("name", tool.name)
                .put("description", tool.description)
                .put("parameters", parseObject(tool.parametersJson, "工具 ${tool.name} 的参数 Schema 无效"))
            tool.strict?.let { function.put("strict", it) }
            put(JSONObject().put("type", "function").put("function", function))
        }
    }

    fun anthropicTools(tools: List<AiToolDefinition>): JSONArray = JSONArray().apply {
        tools.forEach { tool ->
            val encoded = JSONObject()
                .put("name", tool.name)
                .put("description", tool.description)
                .put("input_schema", parseObject(tool.parametersJson, "工具 ${tool.name} 的参数 Schema 无效"))
            tool.strict?.let { encoded.put("strict", it) }
            put(encoded)
        }
    }

    private fun AiAgentMessage.textContent(): String = blocks
        .filterIsInstance<AiAgentBlock.Text>()
        .joinToString(separator = "") { it.text }

    private fun parseObject(value: String, errorMessage: String): JSONObject = runCatching {
        JSONObject(value.ifBlank { "{}" })
    }.getOrElse { throw IllegalArgumentException(errorMessage, it) }
}

internal class OpenAiAgentStreamAccumulator {
    private data class MutableToolCall(
        var id: String = "",
        var name: String = "",
        val arguments: StringBuilder = StringBuilder(),
    )

    private val textDeltas = mutableListOf<String>()
    private val reasoning = StringBuilder()
    private val calls = sortedMapOf<Int, MutableToolCall>()
    private var stopReason: String? = null

    /** Returns reasoning text emitted by this chunk so the caller can update its UI. */
    fun accept(json: JSONObject): String {
        val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: return ""
        choice.optString("finish_reason").takeIf { it.isNotBlank() }?.let { stopReason = it }
        val delta = choice.optJSONObject("delta") ?: return ""

        val reasoningDelta = delta.opt("reasoning_content").textContent()
            .ifEmpty { delta.opt("reasoning").textContent() }
        reasoning.append(reasoningDelta)
        delta.opt("content").textContent().takeIf { it.isNotEmpty() }?.let(textDeltas::add)

        val toolCalls = delta.optJSONArray("tool_calls")
        if (toolCalls != null) {
            for (position in 0 until toolCalls.length()) {
                val part = toolCalls.optJSONObject(position) ?: continue
                val index = if (part.has("index")) part.optInt("index") else position
                val target = calls.getOrPut(index) { MutableToolCall() }
                part.optString("id").takeIf { it.isNotBlank() }?.let { target.id = it }
                val function = part.optJSONObject("function")
                function?.optString("name")?.takeIf { it.isNotBlank() }?.let { fragment ->
                    if (target.name.isEmpty()) target.name = fragment
                    else if (target.name != fragment && !target.name.endsWith(fragment)) target.name += fragment
                }
                function?.optString("arguments")?.takeIf { it.isNotEmpty() }?.let(target.arguments::append)
            }
        }
        return reasoningDelta
    }

    fun build(): AiAgentTurnResult {
        val toolCalls = calls.map { (index, value) ->
            require(value.id.isNotBlank()) { "模型返回的第 $index 个工具调用缺少 ID" }
            require(value.name.isNotBlank()) { "模型返回的第 $index 个工具调用缺少名称" }
            AiToolCall(
                id = value.id,
                name = value.name,
                argumentsJson = value.arguments.toString().ifBlank { "{}" },
            )
        }
        val blocks = buildList {
            reasoning.toString().takeIf { it.isNotEmpty() }?.let {
                add(AiAgentBlock.OpenAiReasoning(it))
            }
            textDeltas.joinToString(separator = "").takeIf { it.isNotEmpty() }?.let {
                add(AiAgentBlock.Text(it))
            }
            toolCalls.forEach { add(AiAgentBlock.ToolUse(it)) }
        }
        return AiAgentTurnResult(
            assistantMessage = AiAgentMessage(AiAgentRole.ASSISTANT, blocks),
            textDeltas = textDeltas.toList(),
            toolCalls = toolCalls,
            stopReason = stopReason,
        )
    }
}

internal class AnthropicAgentStreamAccumulator {
    private sealed interface MutableBlock {
        data class Text(val value: StringBuilder) : MutableBlock
        data class Thinking(
            val value: StringBuilder,
            val signature: StringBuilder,
        ) : MutableBlock

        data class RedactedThinking(val data: String) : MutableBlock
        data class ToolUse(
            val id: String,
            val name: String,
            val initialInput: String,
            val partialInput: StringBuilder,
        ) : MutableBlock
    }

    private val blocks = sortedMapOf<Int, MutableBlock>()
    private val textDeltas = mutableListOf<String>()
    private var stopReason: String? = null

    /** Returns reasoning text emitted by this event so the caller can update its UI. */
    fun accept(eventType: String, json: JSONObject): String {
        when (json.optString("type").ifBlank { eventType }) {
            "content_block_start" -> {
                val index = json.optInt("index")
                val block = json.optJSONObject("content_block") ?: return ""
                when (block.optString("type")) {
                    "text" -> blocks[index] = MutableBlock.Text(
                        StringBuilder(block.optString("text")),
                    )

                    "thinking" -> blocks[index] = MutableBlock.Thinking(
                        value = StringBuilder(block.optString("thinking")),
                        signature = StringBuilder(block.optString("signature")),
                    )

                    "redacted_thinking" -> blocks[index] = MutableBlock.RedactedThinking(
                        block.optString("data"),
                    )

                    "tool_use" -> blocks[index] = MutableBlock.ToolUse(
                        id = block.optString("id"),
                        name = block.optString("name"),
                        initialInput = block.optJSONObject("input")?.toString().orEmpty(),
                        partialInput = StringBuilder(),
                    )
                }
            }

            "content_block_delta" -> {
                val index = json.optInt("index")
                val delta = json.optJSONObject("delta") ?: return ""
                when (delta.optString("type")) {
                    "text_delta" -> delta.optString("text").takeIf { it.isNotEmpty() }?.let { value ->
                        (blocks[index] as? MutableBlock.Text)?.value?.append(value)
                        textDeltas += value
                    }

                    "thinking_delta" -> {
                        val value = delta.optString("thinking")
                        (blocks[index] as? MutableBlock.Thinking)?.value?.append(value)
                        return value
                    }

                    "signature_delta" -> (blocks[index] as? MutableBlock.Thinking)
                        ?.signature
                        ?.append(delta.optString("signature"))

                    "input_json_delta" -> (blocks[index] as? MutableBlock.ToolUse)
                        ?.partialInput
                        ?.append(delta.optString("partial_json"))
                }
            }

            "message_delta" -> json.optJSONObject("delta")
                ?.optString("stop_reason")
                ?.takeIf { it.isNotBlank() }
                ?.let { stopReason = it }
        }
        return ""
    }

    fun build(): AiAgentTurnResult {
        val encodedBlocks = blocks.map { (index, block) ->
            when (block) {
                is MutableBlock.Text -> AiAgentBlock.Text(block.value.toString())
                is MutableBlock.Thinking -> AiAgentBlock.AnthropicThinking(
                    thinking = block.value.toString(),
                    signature = block.signature.toString(),
                )

                is MutableBlock.RedactedThinking -> AiAgentBlock.AnthropicRedactedThinking(block.data)
                is MutableBlock.ToolUse -> {
                    require(block.id.isNotBlank()) { "模型返回的第 $index 个工具调用缺少 ID" }
                    require(block.name.isNotBlank()) { "模型返回的第 $index 个工具调用缺少名称" }
                    val arguments = block.partialInput.toString().ifBlank {
                        block.initialInput.ifBlank { "{}" }
                    }
                    AiAgentBlock.ToolUse(AiToolCall(block.id, block.name, arguments))
                }
            }
        }
        return AiAgentTurnResult(
            assistantMessage = AiAgentMessage(AiAgentRole.ASSISTANT, encodedBlocks),
            textDeltas = textDeltas.toList(),
            toolCalls = encodedBlocks.filterIsInstance<AiAgentBlock.ToolUse>().map { it.call },
            stopReason = stopReason,
        )
    }
}

private fun Any?.textContent(): String = when (this) {
    is String -> this
    is JSONArray -> buildString {
        for (index in 0 until length()) {
            val item = optJSONObject(index) ?: continue
            if (item.optString("type") == "text") append(item.optString("text"))
        }
    }

    else -> ""
}
