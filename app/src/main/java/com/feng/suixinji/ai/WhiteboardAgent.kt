package com.feng.suixinji.ai

import android.content.Context
import com.feng.suixinji.ai.AiAgentBlock.ToolResult
import com.feng.suixinji.ai.AiAgentRole.TOOL
import com.feng.suixinji.ui.editor.CanvasElement
import com.feng.suixinji.ui.studio.StudioWebSearchController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * 随心记白板 Agent —— 用原生 function calling 驱动"边讲边画"的本地工具循环。
 *
 * 它把 [WhiteboardTools] 的白板工具（可选再加 search_image 配图工具）交给模型，模型自主决定
 * 何时画图、画什么、画几步。每成功执行一次白板工具，就通过 [onBoard] 回调把最新场景快照
 * 推给 UI 增量上屏——因此同一个引擎既能给 Studio 做内联预览，也能直接把元素落到笔记白板。
 *
 * 循环结构沿用图片搜索 agent 的"思考 → 调用工具 → 再思考"范式，最多 [maxTurns] 轮防失控。
 */
object WhiteboardAgent {

    /** 配图搜索工具（原 StudioImageAgentLoop 内定义，现由本引擎统一承载）。 */
    private val SEARCH_IMAGE_TOOL = AiToolDefinition(
        name = "search_image",
        description = "搜索网络图片并返回图片直链 URL 列表。用于在回答中插入配图。每次调用搜索一个关键词。" +
            "短回答通常搜 1-2 次即可，长回答最多搜 6 次。关键词要简短（1-4 个字），指向不同事物，不要相似或重复。",
        parametersJson = """
            {"type":"object","properties":{
            "query":{"type":"string","description":"图片搜索关键词，简短具体"}
            },"required":["query"],"additionalProperties":false}
        """.trimIndent(),
    )

    data class Result(
        /** 最终回答文本（可能含 image_resolved:url1|url2 占位符）。 */
        val answer: String,
        /** 模型在白板上画出的全部元素（可为空——不是每个问题都适合画图）。 */
        val board: List<CanvasElement>,
        /** 配图搜索历史：query -> urls。 */
        val searches: List<Pair<String, List<String>>>,
    )

    /**
     * 运行白板 agent loop。
     *
     * 循环范式：思考 → 调用一个工具 → 拿到结果再思考 → 调用下一个工具 → ... → 写正文。
     * 为了让 search_image 真正变成"思考中逐张搜"而不是"正式回答时一次性批量搜"，
     * 本 loop 对模型在同一轮里返回的多个 search_image 调用做交错处理：
     * 只执行第一个，其余用 ToolResult 告知模型"等本轮搜索完成后再决定是否继续搜"，
     * 强制下一轮由模型基于已拿到结果重新决策。
     *
     * 白板工具不受此限制——一个 turn 里画多个节点是合理的，会按顺序批量执行。
     *
     * @param includeImageSearch 是否同时提供 search_image 工具（Studio 对话开，编辑器实时绘制关）。
     * @param pageId 生成元素所属页面 id（编辑器落点用当前活动页 id，Studio 用新场景页 id）。
     * @param onBoard 每次白板工具成功执行后的场景快照回调（流式增量渲染）。
     * @param onSearch 每次配图搜索回调（query, urls），用于行动轨迹。
     */
    suspend fun run(
        context: Context,
        systemPrompt: String,
        question: String,
        history: List<AiAgentMessage>,
        options: ChatOptions,
        includeImageSearch: Boolean,
        controller: StudioWebSearchController?,
        pageId: String,
        scope: CoroutineScope,
        maxTurns: Int = 20,
        /** 每放下一个白板元素后的停顿（毫秒），让绘制过程可见地一笔一笔展开。0 为不停顿。 */
        drawPaceMs: Long = 0L,
        onReasoning: suspend (String) -> Unit = {},
        onDelta: suspend (String) -> Unit = {},
        onBoard: suspend (List<CanvasElement>) -> Unit = {},
        onSearch: suspend (query: String, urls: List<String>) -> Unit = { _, _ -> },
        /** 每次白板工具调用后回调（工具名、给模型的 ToolResult 文本），UI 据此追加 DRAW 行动轨迹。 */
        onDraw: suspend (toolName: String, toolResult: String) -> Unit = { _, _ -> },
    ): Result {
        val tools = WhiteboardTools.TOOLS + if (includeImageSearch) listOf(SEARCH_IMAGE_TOOL) else emptyList()
        val scene = WhiteboardScene(pageId = pageId)
        val searches = mutableListOf<Pair<String, List<String>>>()

        var currentMessages = history + AiAgentMessage.user(question)
        var lastText = ""

        for (turn in 0 until maxTurns) {
            val turnResult = ModelAiClient.executeAgentTurn(
                context = context,
                systemPrompt = systemPrompt,
                messages = currentMessages,
                tools = tools,
                options = options,
                requireTool = false,
                onReasoning = onReasoning,
                // 把中间 turn 的文本也流式吐给 UI：调用工具的轮次里若模型先写了一段说明，
                // 用户能立刻看到；最终回答轮的 text 同样走这个 sink。
                onTextDelta = onDelta,
            ).getOrElse { e ->
                if (lastText.isBlank()) throw e
                return Result(lastText, scene.snapshot(), searches)
            }

            currentMessages = currentMessages + turnResult.assistantMessage

            // 文本已通过上面 onTextDelta 流式吐给 UI，这里只更新 lastText 作为最终答案的兜底快照，
            // 不能再 onDelta 一次性输出整段，否则会和流式增量重复。
            if (turnResult.text.isNotEmpty()) {
                lastText = turnResult.text
            }

            // 没有工具调用 → 模型给出最终回答，结束 loop
            if (turnResult.toolCalls.isEmpty()) {
                // 画过图但正文太短（模型可能只画图没写解释）：追加一轮提示让模型解释自己画的内容。
                // 把画布全貌描述作为 user 消息注入，模型据此写解释，确保"图与解释对得上"。
                if (scene.snapshot().isNotEmpty() && lastText.trim().length < 20) {
                    val desc = scene.sceneDescription()
                    currentMessages = currentMessages + AiAgentMessage.user(
                        "你已经画完了图。请基于以下画布全貌，写一段文字解释这张图表达了什么、" +
                            "各部分含义、读者应该怎么看。不要重新调用画图工具，直接写解释即可。\n\n$desc"
                    )
                    continue
                }
                return Result(finalizeText(lastText, scene), scene.snapshot(), searches)
            }

            val toolOutputs = mutableListOf<ToolResult>()

            // 1. 先执行白板工具（批量是合理的，按模型给出的顺序逐个落到画布）
            for (toolCall in turnResult.toolCalls) {
                if (toolCall.name in WhiteboardTools.NAMES) {
                    val output = WhiteboardTools.apply(scene, toolCall)
                    toolOutputs += ToolResult(toolCall.id, output.content, output.isError)
                    onBoard(scene.snapshot())
                    // 把这次绘制作为一步行动轨迹上报给 UI（工具名 + 给模型的结果摘要）
                    onDraw(toolCall.name, output.content)
                    // 一笔一停，让用户看到实时的作图过程（而不是一整批瞬间出现）
                    if (drawPaceMs > 0 && !output.isError) delay(drawPaceMs)
                } else if (toolCall.name != "search_image") {
                    toolOutputs += ToolResult(
                        toolCall.id, "未知工具：${toolCall.name}", isError = true,
                    )
                }
            }

            // 2. search_image 做交错处理：一轮只执行第一个，其余回退让模型下一轮重新决策。
            //    这是为了逼出"思考 → 搜图1 → 思考 → 搜图2 → ... → 写正文"的真正 loop，
            //    而不是模型在最终回答时一次性批量调用所有 search_image。
            val imageSearchCalls = turnResult.toolCalls.filter { it.name == "search_image" }
            if (imageSearchCalls.isNotEmpty()) {
                val first = imageSearchCalls.first()
                toolOutputs += runImageSearch(context, controller, first, searches, onSearch)
                for (skipped in imageSearchCalls.drop(1)) {
                    toolOutputs += ToolResult(
                        toolCallId = skipped.id,
                        content = "本轮的另一个图片搜索已暂停。请先看上面那个搜索的结果，" +
                            "再决定是否需要继续搜索其他关键词。不要在同一轮里同时调用多个 search_image，" +
                            "一次只调用一个，等结果回来后再思考下一步。",
                        isError = false,
                    )
                }
            }

            currentMessages = currentMessages + AiAgentMessage(role = TOOL, blocks = toolOutputs)
            // 继续下一轮，模型根据工具结果继续画图/思考或输出最终回答
        }

        // 达到 maxTurns 仍未结束：用最后已知文本和当前场景兜底，不要因为 text 空就报错
        return Result(finalizeText(lastText, scene), scene.snapshot(), searches)
    }

    /**
     * 最终回答文本兜底：模型可能只画图没写正文（例如纯图示讲解），此时不要让 UI 报"没有收到回答"。
     * 有 board 元素就给一段引导用户看图的占位文本；有搜图结果就给"已在白板绘制图示"。
     */
    private fun finalizeText(text: String, scene: WhiteboardScene): String {
        if (text.isNotBlank()) return text
        val board = scene.snapshot()
        return if (board.isNotEmpty()) {
            "已在白板上绘制图示，详见上方画布。"
        } else {
            ""
        }
    }

    private suspend fun runImageSearch(
        context: Context,
        controller: StudioWebSearchController?,
        toolCall: AiToolCall,
        searches: MutableList<Pair<String, List<String>>>,
        onSearch: suspend (query: String, urls: List<String>) -> Unit,
    ): ToolResult {
        val query = runCatching {
            val args = JSONObject(toolCall.argumentsJson.ifBlank { "{}" })
            args.optString("query").ifBlank { args.optString("q") }
        }.getOrNull().orEmpty().trim()

        if (query.isEmpty()) {
            return ToolResult(toolCall.id, "缺少 query 参数", isError = true)
        }

        val urls = StudioImageSearchTool.search(context, controller, query, maxPerQuery = 4)
        searches += query to urls
        onSearch(query, urls)

        val resultText = if (urls.isEmpty()) {
            "未找到 '$query' 的图片，请换一个关键词或不要为这个事物配图。"
        } else {
            "找到 ${urls.size} 张图片，URL 如下（用 image_resolved: 前缀插入到 Markdown 中）：\n" +
                urls.joinToString("\n")
        }
        return ToolResult(toolCall.id, resultText, isError = false)
    }
}
