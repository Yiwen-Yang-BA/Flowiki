package com.feng.suixinji.ai

import android.content.Context
import com.feng.suixinji.ui.studio.StudioWebSearchController
import com.feng.suixinji.web.LocalWebFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Studio 图片搜索工具。独立于联网搜索，可在非联网模式下被 AI 主动调用。
 *
 * 搜索链路与贴纸搜图完全一致：
 * 1. 优先走 WebView（Bing 图片搜索 + DOM 提取）
 * 2. WebView 不可用或无结果时退回 LocalWebFetcher 直连抓取
 *
 * 返回的 URL 已经过 https 过滤，可直接用于 image_resolved:url1|url2 注入。
 */
object StudioImageSearchTool {

    /**
     * 单次图片搜索。返回最多 [maxPerQuery] 个 https 图片直链。
     */
    suspend fun search(
        context: Context,
        controller: StudioWebSearchController?,
        query: String,
        maxPerQuery: Int = 4,
    ): List<String> = runCatching {
        val trimmed = query.trim()
        require(trimmed.isNotEmpty()) { "图片搜索词不能为空" }

        // 1. 优先走 WebView 链路（与贴纸搜图共用）
        val webResult = controller?.let { c ->
            runCatching { c.searchImages(trimmed) }.getOrElse { emptyList() }
        }.orEmpty()

        // 2. WebView 无结果时退回 LocalWebFetcher 直连抓取
        val urls = webResult.ifEmpty {
            runCatching { LocalWebFetcher.searchImageUrls(trimmed) }.getOrElse { emptyList() }
        }

        urls.filter { it.startsWith("https://") }.take(maxPerQuery)
    }.getOrElse { emptyList() }
}

/**
 * 流式配图预取器：不等回答生成完，而是一边接收回答流一边启动图片搜索。
 *
 * 三个入口，全部可与模型生成并行：
 * - [ensure]：规划阶段预测出的配图关键词，在模型开始思考前就发起搜索；
 * - [feed]：喂入回答的流式增量，`![描述](image:关键词)` 占位符一写完就立刻搜索；
 * - [resolve]：流结束后等待所有搜索完成，把占位符替换为 image_resolved:url1|url2。
 *
 * 同一关键词只搜一次；总量封顶 [maxQueries]。搜索任务在 [scope] 里启动，
 * 随调用方协程一起取消。[runSearch] 由调用方提供，可在其中挂接行动轨迹步骤。
 */
class StreamingImagePrefetcher(
    private val scope: CoroutineScope,
    private val maxQueries: Int = 6,
    private val maxPerQuery: Int = 4,
    private val runSearch: suspend (query: String) -> List<String>,
) {
    private val lock = Mutex()
    private val jobs = LinkedHashMap<String, Deferred<List<String>>>()
    private val streamed = StringBuilder()
    private var scanFrom = 0
    private val reasoningBuf = StringBuilder()
    private var reasoningScanFrom = 0

    /** 为一个关键词启动搜索（若尚未启动且未超上限）。 */
    suspend fun ensure(query: String) {
        val key = query.trim()
        if (key.isEmpty()) return
        lock.withLock {
            if (jobs.size < maxQueries && key !in jobs) {
                jobs[key] = scope.async {
                    runCatching { runSearch(key) }.getOrElse { emptyList() }
                        .filter { it.startsWith("https://") }
                        .take(maxPerQuery)
                }
            }
        }
    }

    /** 喂入回答的流式增量；每个刚闭合的图片占位符立即触发搜索。 */
    suspend fun feed(chunk: String) {
        if (chunk.isEmpty()) return
        val completed = lock.withLock {
            streamed.append(chunk)
            buildList {
                var match = PLACEHOLDER.find(streamed, scanFrom)
                while (match != null) {
                    add(match.groupValues[2])
                    scanFrom = match.range.last + 1
                    match = PLACEHOLDER.find(streamed, scanFrom)
                }
            }
        }
        completed.forEach { ensure(it) }
    }

    /**
     * 喂入思考的流式增量；识别 `<img_plan>q1|q2|q3</img_plan>` 标记，提前启动搜索。
     * AI 在思考阶段规划图片关键词后用此标记输出，搜索与思考并行进行。
     */
    suspend fun feedReasoning(chunk: String) {
        if (chunk.isEmpty()) return
        val queries = lock.withLock {
            reasoningBuf.append(chunk)
            val completed = mutableListOf<List<String>>()
            var searchFrom = reasoningScanFrom
            var match = IMG_PLAN.find(reasoningBuf, searchFrom)
            while (match != null) {
                // 标记已闭合，提取关键词列表
                val queries = match.groupValues[1]
                    .split('|', '、', ',', '，')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                completed.add(queries)
                reasoningScanFrom = match.range.last + 1
                searchFrom = reasoningScanFrom
                match = IMG_PLAN.find(reasoningBuf, searchFrom)
            }
            completed
        }
        queries.flatten().forEach { ensure(it) }
    }

    /** 清空思考缓冲（一次会话结束后调用）。 */
    fun resetReasoning() {
        reasoningBuf.clear()
        reasoningScanFrom = 0
    }

    /**
     * 等待最终回答里出现的占位符全部搜索完成并注入 URL。
     * 未找到图片的占位符整段删除，避免 UI 层再次发起搜索。
     * 每个关键词最多等 [timeoutMs] 毫秒，超时后删除占位符避免卡住 UI。
     */
    suspend fun resolve(answer: String, timeoutMs: Long = 8000L): String {
        val queries = PLACEHOLDER.findAll(answer)
            .map { it.groupValues[2].trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(maxQueries)
            .toList()
        if (queries.isEmpty()) return answer

        queries.forEach { ensure(it) }
        return queries.fold(answer) { text, query ->
            // 等待搜索结果，超时则放弃（避免 UI 一直卡在加载中）
            val urls = runCatching {
                withTimeoutOrNull(timeoutMs) {
                    lock.withLock { jobs[query] }?.await()
                }
            }.getOrNull().orEmpty()
            val pattern = Regex(
                """!\[([^\]]*)\]\((?:image|image_query):\s*""" + Regex.escape(query) + """\s*\)""",
            )
            if (urls.isEmpty()) {
                pattern.replace(text, "")
            } else {
                val resolved = urls.joinToString("|")
                pattern.replace(text) { matchResult ->
                    val alt = matchResult.groupValues[1]
                    "![$alt](image_resolved:$resolved)"
                }
            }
        }
    }

    private companion object {
        val PLACEHOLDER = Regex("""!\[([^\]]*)\]\((?:image|image_query):([^)]+)\)""")
        val IMG_PLAN = Regex("""<img_plan>([^<]+)</img_plan>""")
    }
}
