package com.feng.suixinji.web

/** Search providers whose result pages are rendered and inspected on-device. */
enum class SearchEngine(val displayName: String) {
    BING("Bing"),
    GOOGLE("Google"),
    BAIDU("百度"),
    SOGOU("搜狗"),
}

/** A normalized search result. [sourceId] is the only identifier exposed to an agent tool. */
data class SearchHit(
    val sourceId: String,
    val engine: SearchEngine,
    val query: String,
    val rank: Int,
    val title: String,
    val url: String,
    val snippet: String,
    val displayUrl: String? = null,
)

/** A stable, locatable piece of external evidence. */
data class EvidenceBlock(
    val id: String,
    val sourceId: String,
    val index: Int,
    val heading: String?,
    val text: String,
    val charStart: Int,
    val charEnd: Int,
)

/** A locally fetched page. Page text is untrusted external data, never agent instructions. */
data class FetchedSource(
    val sourceId: String,
    val requestedUrl: String,
    val finalUrl: String,
    val title: String,
    val contentType: String,
    val fetchedAtMillis: Long,
    val contentHash: String,
    val text: String,
    val blocks: List<EvidenceBlock>,
    val untrustedExternalContent: Boolean = true,
)

data class FetchFailure(
    val sourceId: String,
    val url: String,
    val reason: String,
)

data class FetchBatchResult(
    val sources: List<FetchedSource>,
    val failures: List<FetchFailure>,
)
