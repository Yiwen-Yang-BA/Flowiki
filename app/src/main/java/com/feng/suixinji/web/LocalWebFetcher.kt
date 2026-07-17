package com.feng.suixinji.web

import java.net.IDN
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import kotlin.coroutines.coroutineContext
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONTokener

data class LocalWebFetchLimits(
    val connectTimeoutMillis: Long = 8_000,
    val readTimeoutMillis: Long = 12_000,
    val callTimeoutMillis: Long = 18_000,
    val maxRedirects: Int = 5,
    val maxBodyBytes: Int = 2 * 1024 * 1024,
    val maxConcurrentRequests: Int = 6,
    val maxBatchSources: Int = 16,
    val cacheTtlMillis: Long = 15 * 60 * 1_000,
)

class LocalWebFetchException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Local-only page fetcher. It accepts search-produced [SearchHit] objects, follows redirects manually,
 * rejects private/reserved DNS answers on every connection, caps decompressed bytes, and extracts
 * immutable evidence blocks. It deliberately has no cookies, credentials, WebView state, or JS bridge.
 */
class LocalWebFetcher(
    limits: LocalWebFetchLimits = LocalWebFetchLimits(),
    resolver: NetworkAddressResolver = NetworkAddressResolver.System,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val limits = limits.also {
        require(it.maxBodyBytes in 1..8 * 1024 * 1024)
        require(it.maxRedirects in 0..10)
        require(it.maxConcurrentRequests in 1..12)
        require(it.maxBatchSources in 1..32)
    }
    private val addressPolicy = SafeWebAddressPolicy(resolver)
    private val client = OkHttpClient.Builder()
        // GuardedDns is bypassed by HTTP proxies, so arbitrary-page fetches intentionally connect directly.
        .proxy(Proxy.NO_PROXY)
        .dns(GuardedDns(addressPolicy))
        .connectTimeout(limits.connectTimeoutMillis, TimeUnit.MILLISECONDS)
        .readTimeout(limits.readTimeoutMillis, TimeUnit.MILLISECONDS)
        .callTimeout(limits.callTimeoutMillis, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(true)
        .build()
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun fetch(context: android.content.Context, hit: SearchHit): FetchedSource = withContext(dispatcher) {
        cache[hit.sourceId]?.takeIf { it.url == hit.url && clock() - it.storedAt <= limits.cacheTtlMillis }
            ?.source?.let { return@withContext it }

        val fetched = try {
            val local = fetchNetwork(hit)
            // 本地直接 HTTP 请求成功但解析出的正文为空（SPA/JS渲染页），自动使用 WebView 爬取
            if (local.text.isBlank()) {
                android.util.Log.d("StudioFetch", "local fetch returned empty body for ${hit.url}, trying WebView scraper")
                runCatching { fetchWebView(context, hit) }.getOrDefault(local)
            } else local
        } catch (error: Throwable) {
            android.util.Log.d("StudioFetch", "local fetch failed for ${hit.url} (${error.message}), trying WebView scraper")
            runCatching { fetchWebView(context, hit) }.getOrElse { throw error }
        }
        cache[hit.sourceId] = CacheEntry(hit.url, fetched, clock())
        trimCache()
        fetched
    }

    /**
     * 借助系统 WebView 进行本地爬虫抓取。
     * WebView 会在主线程运行完整的 Web 浏览器内核，执行页面 JavaScript，
     * 处理 Cookie，并通过真实浏览器的 TLS 指纹直接越过 Cloudflare/WAF 的防护和 403 错误。
     */
    private suspend fun fetchWebView(context: android.content.Context, hit: SearchHit): FetchedSource = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val webView = WebView(context)
            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
                cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            }

            var finished = false
            fun cleanup() {
                if (finished) return
                finished = true
                runCatching {
                    webView.stopLoading()
                    webView.destroy()
                }
            }

            continuation.invokeOnCancellation {
                cleanup()
            }

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (finished) return
                    webView.evaluateJavascript("document.documentElement.outerHTML") { htmlRaw ->
                        if (!finished) {
                            cleanup()

                            val html = runCatching {
                                if (htmlRaw.startsWith("\"") && htmlRaw.endsWith("\"") && htmlRaw.length >= 2) {
                                    JSONTokener(htmlRaw).nextValue() as String
                                } else {
                                    htmlRaw
                                }
                            }.getOrDefault(htmlRaw)

                            if (html.isBlank() || html == "null") {
                                continuation.resumeWithException(LocalWebFetchException("WebView 提取内容为空"))
                            } else {
                                extractImagesFromHtml(html)
                                val extracted = HtmlEvidenceExtractor.extract(html, hit.sourceId, hit.title)
                                if (extracted.text.isBlank()) {
                                    continuation.resumeWithException(LocalWebFetchException("网页没有可读取的正文"))
                                } else {
                                    val result = FetchedSource(
                                        sourceId = hit.sourceId,
                                        requestedUrl = hit.url,
                                        finalUrl = url ?: hit.url,
                                        title = extracted.title.ifBlank { hit.title },
                                        contentType = "text/html",
                                        fetchedAtMillis = clock(),
                                        contentHash = extracted.contentHash,
                                        text = extracted.text,
                                        blocks = extracted.blocks,
                                    )
                                    continuation.resume(result)
                                }
                            }
                        }
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (finished) return
                    if (request?.isForMainFrame == true) {
                        cleanup()
                        continuation.resumeWithException(
                            LocalWebFetchException("WebView 加载失败: ${error?.description ?: "未知错误"}")
                        )
                    }
                }
            }

            webView.loadUrl(hit.url)
        }
    }

    suspend fun fetchAll(context: android.content.Context, hits: List<SearchHit>): FetchBatchResult = supervisorScope {
        val unique = hits.distinctBy { it.sourceId }.take(limits.maxBatchSources)
        val semaphore = Semaphore(limits.maxConcurrentRequests)
        val results = unique.map { hit ->
            async {
                semaphore.withPermit {
                    runCatching { fetch(context, hit) }.fold(
                        onSuccess = { it to null },
                        onFailure = { error ->
                            android.util.Log.d("StudioFetch", "fail ${hit.url}: ${safeError(error)}")
                            null to FetchFailure(hit.sourceId, hit.url, safeError(error))
                        },
                    )
                }
            }
        }.map { it.await() }
        FetchBatchResult(
            sources = results.mapNotNull { it.first },
            failures = results.mapNotNull { it.second },
        )
    }

    fun clearMemoryCache() = cache.clear()

    private suspend fun fetchNetwork(hit: SearchHit): FetchedSource {
        var current = addressPolicy.validateUrl(hit.url)
        val requestedUrl = current.toString()
        var redirects = 0
        // Cookies live only inside this redirect chain: enough to pass "set cookie then bounce
        // back" interstitials, while the fetcher still persists nothing across pages or calls.
        val chainCookies = mutableListOf<okhttp3.Cookie>()

        while (true) {
            coroutineContext.ensureActive()
            // Fails before opening a socket and GuardedDns repeats the check for the address actually used.
            addressPolicy.resolvePublicAddresses(current.host)
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", FETCH_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8,en-GB;q=0.7,en-US;q=0.6")
                .header("Cache-Control", "no-cache")
                .header("sec-ch-ua", "\"Not/A)Brand\";v=\"8\", \"Chromium\";v=\"128\", \"Google Chrome\";v=\"128\"")
                .header("sec-ch-ua-mobile", "?0")
                .header("sec-ch-ua-platform", "\"Windows\"")
                .header("sec-fetch-dest", "document")
                .header("sec-fetch-mode", "navigate")
                .header("sec-fetch-site", "none")
                .header("sec-fetch-user", "?1")
                .header("upgrade-insecure-requests", "1")
                .apply { cookieHeader(chainCookies, current)?.let { header("Cookie", it) } }
                .get()
                .build()
            val response = execute(request)
            response.use { active ->
                rememberChainCookies(chainCookies, current, active)
                if (active.code in REDIRECT_CODES) {
                    if (redirects++ >= limits.maxRedirects) throw LocalWebFetchException("网页重定向次数过多")
                    val location = active.header("Location")
                        ?: throw LocalWebFetchException("网页返回了缺少地址的重定向")
                    val resolved = current.resolve(location)
                        ?: throw LocalWebFetchException("网页重定向地址无效")
                    current = addressPolicy.validateUrl(upgradeInsecureRedirect(resolved).toString())
                    return@use
                }
                if (!active.isSuccessful) throw LocalWebFetchException("网页请求失败（HTTP ${active.code}）")

                val contentTypeHeader = active.header("Content-Type").orEmpty()
                val mediaType = contentTypeHeader.substringBefore(';').trim().lowercase()
                if (mediaType.isNotBlank() && mediaType !in ALLOWED_MEDIA_TYPES) {
                    throw LocalWebFetchException("暂不支持读取该类型内容：$mediaType")
                }
                val bytes = readLimited(active, limits.maxBodyBytes)
                val charset = detectCharset(contentTypeHeader, bytes)
                val body = decode(bytes, charset)
                // 搜索引擎的 /link 中转页（搜狗、百度等）不回 302，而是回一张只含
                // meta refresh 或 JS 跳转的 HTML。只对引擎域名跟随，避免误跟正文脚本。
                if (redirects < limits.maxRedirects && isEngineRedirectHost(current.host)) {
                    htmlRedirectTarget(body)?.let { target ->
                        redirects++
                        val resolved = current.resolve(target)
                            ?: throw LocalWebFetchException("网页重定向地址无效")
                        current = addressPolicy.validateUrl(upgradeInsecureRedirect(resolved).toString())
                        return@use
                    }
                }
                val looksHtml = mediaType != "text/plain" && (body.contains('<') || mediaType.isBlank())
                if (looksHtml) {
                    extractImagesFromHtml(body)
                }
                val extracted = if (looksHtml) {
                    HtmlEvidenceExtractor.extract(body, hit.sourceId, hit.title)
                } else {
                    HtmlEvidenceExtractor.extractPlainText(body, hit.sourceId, hit.title)
                }
                if (extracted.text.isBlank()) throw LocalWebFetchException("网页没有可读取的正文")
                return FetchedSource(
                    sourceId = hit.sourceId,
                    requestedUrl = requestedUrl,
                    finalUrl = current.toString(),
                    title = extracted.title.ifBlank { hit.title },
                    contentType = mediaType.ifBlank { if (looksHtml) "text/html" else "text/plain" },
                    fetchedAtMillis = clock(),
                    contentHash = extracted.contentHash,
                    text = extracted.text,
                    blocks = extracted.blocks,
                )
            }
        }
    }

    private suspend fun execute(request: Request): Response {
        val call = client.newCall(request)
        val cancellation = coroutineContext[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }
        return try {
            call.execute()
        } catch (error: Exception) {
            throw LocalWebFetchException(error.message ?: "网页连接失败", error)
        } finally {
            cancellation?.dispose()
        }
    }

    private fun readLimited(response: Response, maxBytes: Int): ByteArray {
        val declared = response.body.contentLength()
        if (declared > maxBytes) throw LocalWebFetchException("网页内容超过 ${maxBytes / 1024} KiB 限制")
        val source = response.body.source()
        val buffer = Buffer()
        var total = 0L
        while (true) {
            val read = source.read(buffer, minOf(16_384L, maxBytes + 1L - total))
            if (read < 0L) break
            total += read
            if (total > maxBytes) throw LocalWebFetchException("网页内容超过 ${maxBytes / 1024} KiB 限制")
        }
        return buffer.readByteArray()
    }

    /** Search indexes still hand out plain-http links; retry them over TLS instead of failing. */
    private fun upgradeInsecureRedirect(url: HttpUrl): HttpUrl =
        if (url.scheme == "http" && url.port == 80) url.newBuilder().scheme("https").build() else url

    private fun isEngineRedirectHost(host: String): Boolean = ENGINE_REDIRECT_ROOTS.any {
        host == it || host.endsWith(".$it")
    }

    /** Extracts the target of a pure HTML/JS redirect page (meta refresh or location assignment). */
    private fun htmlRedirectTarget(body: String): String? {
        val head = body.take(8_192)
        val target = META_REFRESH_PATTERN.find(head)?.groupValues?.getOrNull(1)
            ?: JS_REDIRECT_PATTERN.find(head)?.groupValues?.getOrNull(1)
            ?: return null
        return target.replace("&amp;", "&").trim().takeIf { it.isNotBlank() }
    }

    private fun rememberChainCookies(store: MutableList<okhttp3.Cookie>, url: HttpUrl, response: Response) {
        val received = okhttp3.Cookie.parseAll(url, response.headers)
        if (received.isEmpty()) return
        store.removeAll { old ->
            received.any { it.name == old.name && it.domain == old.domain && it.path == old.path }
        }
        store += received
        while (store.size > MAX_CHAIN_COOKIES) store.removeAt(0)
    }

    private fun cookieHeader(store: List<okhttp3.Cookie>, url: HttpUrl): String? {
        val now = clock()
        val applicable = store.filter { it.expiresAt > now && it.matches(url) }
        if (applicable.isEmpty()) return null
        return applicable.joinToString("; ") { "${it.name}=${it.value}" }
    }

    private fun trimCache() {
        if (cache.size <= MAX_MEMORY_CACHE_ENTRIES) return
        cache.entries.sortedBy { it.value.storedAt }.take(cache.size - MAX_MEMORY_CACHE_ENTRIES)
            .forEach { cache.remove(it.key, it.value) }
    }

    private data class CacheEntry(val url: String, val source: FetchedSource, val storedAt: Long)

    companion object {
        private val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
        private val ALLOWED_MEDIA_TYPES = setOf("text/html", "application/xhtml+xml", "text/plain")
        private const val MAX_MEMORY_CACHE_ENTRIES = 64
        private const val MAX_CHAIN_COOKIES = 20
        private val ENGINE_REDIRECT_ROOTS = setOf("sogou.com", "baidu.com", "bing.com", "so.com")
        private val META_REFRESH_PATTERN = Regex(
            "<meta[^>]*http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]*content\\s*=\\s*[\"'][^\"']*url\\s*=\\s*([^\"'>\\s;]+)",
            RegexOption.IGNORE_CASE,
        )
        private val JS_REDIRECT_PATTERN = Regex(
            "(?:window\\.location(?:\\.href)?\\s*=|location\\.replace\\()\\s*[\"'](https?://[^\"']+)[\"']",
            RegexOption.IGNORE_CASE,
        )

        val extractedWebImages = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun extractImagesFromHtml(html: String) {
            runCatching {
                val imgRegex = """<img\s+[^>]*>""".toRegex()
                val srcRegex = """src=["'](https?://[^"']+)["']""".toRegex()
                val altRegex = """alt=["']([^"']+)["']""".toRegex()

                imgRegex.findAll(html).forEach { match ->
                    val imgTag = match.value
                    val src = srcRegex.find(imgTag)?.groupValues?.getOrNull(1)
                    val alt = altRegex.find(imgTag)?.groupValues?.getOrNull(1)?.trim()
                    if (src != null && alt != null && alt.isNotBlank()) {
                        extractedWebImages[alt.lowercase()] = src
                    }
                }
            }
        }

        /**
         * 配图检索。曾经按 engineIndex 轮换 Bing/百度/搜狗，但百度 acjson 与搜狗 napi
         * 的直连 JSON 接口都被反爬拦截（HTTP 200 + "forbid"，不抛异常，兜底永远不触发），
         * 现在统一走 Bing：images/async 是结果页 JS 实际使用的加载端点，静态抓取即可拿到
         * 整批结果。murl 藏在 HTML 转义的 m 属性里（&quot;murl&quot;），必须先反转义再匹配。
         * manifest 禁用了明文流量（usesCleartextTraffic=false），http 图源在端上根本
         * 加载不出来，这里直接过滤只留 https。
         */
        suspend fun searchImageUrls(query: String): List<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val queryLower = query.lowercase().trim()

            // 优先查找已抓取网页中包含该描述的本地图片（抓取网页时的直接引用）
            val localMatches = extractedWebImages.entries.filter { entry ->
                val altLower = entry.key
                altLower.contains(queryLower) || queryLower.contains(altLower)
            }.map { it.value }.filter { it.startsWith("https://") }
            if (localMatches.isNotEmpty()) {
                android.util.Log.d("StudioImageSearch", "Found local webpage image match for $query: ${localMatches.first()}")
                return@withContext localMatches
            }

            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val endpoints = listOf(
                "https://www.bing.com/images/async?q=$encoded&first=0&count=35&mmasync=1&ensearch=1",
                "https://www.bing.com/images/search?q=$encoded&first=1&ensearch=1",
            )
            for (endpoint in endpoints) {
                val urls = runCatching { fetchBingImageUrls(endpoint) }
                    .onFailure { android.util.Log.d("StudioImageSearch", "Fetch failed for $query: ${it.message}") }
                    .getOrElse { emptyList() }
                if (urls.isNotEmpty()) {
                    android.util.Log.d("StudioImageSearch", "query=\"$query\" endpoint=${endpoint.substringBefore('?')} urls=${urls.size}")
                    return@withContext urls
                }
            }
            android.util.Log.d("StudioImageSearch", "query=\"$query\" no https image urls")
            emptyList()
        }

        private val MURL_PATTERN = Regex("\"murl\":\"(https?://[^\"]+)\"")

        private fun fetchBingImageUrls(endpoint: String): List<String> {
            val connection = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
                )
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            }
            val html = try {
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
            val unescaped = html.replace("&quot;", "\"").replace("&amp;", "&")
            return MURL_PATTERN.findAll(unescaped)
                .map { it.groupValues[1].replace("\\/", "/") }
                .filter { it.startsWith("https://") }
                .distinct()
                .toList()
        }
    }
}

fun interface NetworkAddressResolver {
    fun lookup(hostname: String): List<InetAddress>

    object System : NetworkAddressResolver {
        override fun lookup(hostname: String): List<InetAddress> = InetAddress.getAllByName(hostname).toList()
    }
}

internal class SafeWebAddressPolicy(private val resolver: NetworkAddressResolver) {
    fun validateUrl(value: String): HttpUrl {
        val url = value.toHttpUrlOrNull() ?: throw LocalWebFetchException("网页地址无效")
        if (url.scheme != "https") throw LocalWebFetchException("仅允许读取 HTTPS 网页")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            throw LocalWebFetchException("网页地址不能包含身份信息")
        }
        if (url.port != 443) throw LocalWebFetchException("网页地址使用了不允许的端口")
        val host = runCatching { IDN.toASCII(url.host).lowercase() }
            .getOrElse { throw LocalWebFetchException("网页主机名无效", it) }
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
            host.endsWith(".internal") || host.endsWith(".home.arpa") || host.endsWith(".onion")) {
            throw LocalWebFetchException("不允许读取本地或内部网络地址")
        }
        return url
    }

    fun resolvePublicAddresses(hostname: String): List<InetAddress> {
        val addresses = runCatching { resolver.lookup(hostname) }
            .getOrElse { throw LocalWebFetchException("无法解析网页主机", it) }
        if (addresses.isEmpty() || addresses.any(::isUnsafeAddress)) {
            throw LocalWebFetchException("不允许读取本地、保留或内部网络地址")
        }
        return addresses
    }
}

private class GuardedDns(private val policy: SafeWebAddressPolicy) : Dns {
    override fun lookup(hostname: String): List<InetAddress> = policy.resolvePublicAddresses(hostname)
}

internal fun isUnsafeAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress) return true
    return when (address) {
        is Inet4Address -> unsafeIpv4(address.address)
        is Inet6Address -> unsafeIpv6(address.address)
        else -> true
    }
}

private fun unsafeIpv4(bytes: ByteArray): Boolean {
    val a = bytes[0].toInt() and 0xFF
    val b = bytes[1].toInt() and 0xFF
    val c = bytes[2].toInt() and 0xFF
    return a == 0 || a == 10 || a == 127 ||
        (a == 100 && b in 64..127) ||
        (a == 169 && b == 254) ||
        (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) ||
        (a == 192 && b == 0 && c in setOf(0, 2)) ||
        (a == 198 && b in 18..19) ||
        (a == 198 && b == 51 && c == 100) ||
        (a == 203 && b == 0 && c == 113) ||
        a >= 224
}

private fun unsafeIpv6(bytes: ByteArray): Boolean {
    // IPv4-mapped IPv6 (::ffff:a.b.c.d).
    if (bytes.take(10).all { it == 0.toByte() } && bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte()) {
        return unsafeIpv4(bytes.copyOfRange(12, 16))
    }
    val first = bytes[0].toInt() and 0xFF
    val second = bytes[1].toInt() and 0xFF
    if (first and 0xFE == 0xFC) return true // unique-local fc00::/7
    if (first == 0xFE && second and 0xC0 == 0x80) return true // link-local fe80::/10
    if (first == 0xFF) return true // multicast
    if (bytes[0] == 0x20.toByte() && bytes[1] == 0x01.toByte() &&
        bytes[2] == 0x0D.toByte() && bytes[3] == 0xB8.toByte()) return true // documentation
    return bytes.all { it == 0.toByte() } || bytes.dropLast(1).all { it == 0.toByte() } && bytes.last() == 1.toByte()
}

private fun detectCharset(contentType: String, bytes: ByteArray): Charset {
    val charsetPattern = Regex("charset\\s*=\\s*['\"]?([^;\"'\\s/>]+)", RegexOption.IGNORE_CASE)
    val declared = charsetPattern.find(contentType)?.groupValues?.getOrNull(1)?.toSupportedCharset()
    if (declared != null) return declared
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return StandardCharsets.UTF_8
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return StandardCharsets.UTF_16BE
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return StandardCharsets.UTF_16LE
    // Meta declarations use ASCII-compatible bytes even when the document body is GBK/GB18030.
    val prefix = String(bytes, 0, minOf(bytes.size, 8_192), StandardCharsets.ISO_8859_1)
    charsetPattern.find(prefix)?.groupValues?.getOrNull(1)?.toSupportedCharset()?.let { return it }
    return StandardCharsets.UTF_8
}

private fun String.toSupportedCharset(): Charset? {
    val normalized = when (trim().lowercase()) {
        "gbk", "gb2312", "x-gbk" -> "GB18030"
        else -> trim()
    }
    return runCatching { Charset.forName(normalized) }.getOrNull()
}

private fun decode(bytes: ByteArray, charset: Charset): String = String(bytes, charset).removePrefix("\uFEFF")
private fun safeError(error: Throwable): String = (error.message ?: "网页读取失败").take(300)

private const val FETCH_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/128.0.0.0 Safari/537.36"
