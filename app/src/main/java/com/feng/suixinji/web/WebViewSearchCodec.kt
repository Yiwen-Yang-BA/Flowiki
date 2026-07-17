package com.feng.suixinji.web

import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64

data class WebSearchRequest(
    val engine: SearchEngine,
    val query: String,
    val url: String,
    val extractionScript: String,
    val allowedHosts: Set<String>,
    val userAgent: String = MOBILE_USER_AGENT,
) {
    /** Call this from every main-frame navigation callback before allowing a page to load. */
    fun isAllowedMainFrameUrl(candidate: String): Boolean {
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.let { runCatching { IDN.toASCII(it).lowercase() }.getOrNull() } ?: return false
        return allowedHosts.any { root -> host == root || host.endsWith(".$root") }
    }
}

/**
 * Creates local WebView search requests and decodes evaluateJavascript results.
 * No JavaScript bridge is used: the script returns bounded JSON through ValueCallback only.
 */
object WebViewSearchCodec {
    fun request(engine: SearchEngine, query: String): WebSearchRequest {
        val normalizedQuery = query.trim()
        require(normalizedQuery.isNotEmpty()) { "Search query cannot be blank" }
        val encoded = URLEncoder.encode(normalizedQuery, StandardCharsets.UTF_8.name())
        val (url, hosts) = when (engine) {
            // ensearch=1 forces international Bing: the China edition often replaces the whole
            // result page with brand links that ignore half the query.
            SearchEngine.BING ->
                "https://www.bing.com/search?q=$encoded&count=10&ensearch=1" to setOf("bing.com")
            SearchEngine.GOOGLE ->
                "https://www.google.com/search?q=$encoded&num=10&hl=zh-CN" to setOf("google.com", "google.co.jp")
            // 桌面版 www.baidu.com/s 对无 Cookie 的访问直接 302 到 wappass 图形验证码，
            // WebView 里永远抓不到结果；移动版 m.baidu.com 不设这道墙。
            SearchEngine.BAIDU ->
                "https://m.baidu.com/s?word=$encoded" to setOf("baidu.com")
            SearchEngine.SOGOU ->
                "https://www.sogou.com/web?query=$encoded&num=10" to setOf("sogou.com")
        }
        val userAgent = if (engine == SearchEngine.BAIDU) ANDROID_USER_AGENT else MOBILE_USER_AGENT
        return WebSearchRequest(engine, normalizedQuery, url, extractionScript(engine), hosts, userAgent)
    }

    /** Accepts both direct JSON and the JSON-quoted string returned by evaluateJavascript. */
    fun decode(engine: SearchEngine, query: String, raw: String, maxResults: Int = 10): List<SearchHit> {
        var decoded: Any? = raw
        repeat(3) {
            if (decoded is String) {
                decoded = runCatching { MiniJson.parse(decoded as String) }.getOrElse { return@repeat }
            }
        }
        val root = decoded as? Map<*, *> ?: return emptyList()
        val items = root["items"] as? List<*> ?: return emptyList()
        val seen = mutableSetOf<String>()
        return buildList {
            items.forEach { value ->
                if (size >= maxResults) return@forEach
                val item = value as? Map<*, *> ?: return@forEach
                val title = item.string("title").cleanText().take(300)
                val rawUrl = item.string("url").trim()
                val url = normalizeResultUrl(engine, rawUrl) ?: return@forEach
                val dedupeKey = canonicalDedupeKey(url)
                if (title.isBlank() || !seen.add(dedupeKey)) return@forEach
                add(
                    SearchHit(
                        sourceId = sourceId(engine, url),
                        engine = engine,
                        query = query.trim(),
                        rank = size + 1,
                        title = title,
                        url = url,
                        snippet = item.string("snippet").cleanText().take(1_000),
                        displayUrl = item.string("displayUrl").cleanText().takeIf { it.isNotBlank() }?.take(300),
                    ),
                )
            }
        }
    }

    private fun extractionScript(engine: SearchEngine): String {
        if (engine == SearchEngine.BAIDU) return BAIDU_MOBILE_SCRIPT
        val (containers, titleLinks, snippets, displayUrls) = when (engine) {
            SearchEngine.BING -> Selectors(
                "#b_results > li.b_algo, #b_results > li.b_ans",
                "h2 a[href], h3 a[href]",
                ".b_caption p, .b_snippet, p",
                ".b_attribution, cite",
            )
            SearchEngine.GOOGLE -> Selectors(
                "#search > div, #rso > div, div[data-snhf], div[data-hveid]",
                "a[href] h3",
                ".VwiC3b, [data-sncf], [style*='-webkit-line-clamp']",
                "cite, [role='text']",
            )
            SearchEngine.BAIDU -> Selectors(
                "#content_left .c-container, #content_left .result, #content_left [data-click]",
                "h3 a[href], .c-title a[href]",
                ".c-abstract, [class*='content-right'], [class*='abstract'], .c-span-last",
                ".c-showurl, .c-color-gray, cite",
            )
            SearchEngine.SOGOU -> Selectors(
                "#main .results > div, .results .vrwrap, .results .rb, .results > .result",
                "h3 a[href], h4 a[href]",
                ".str_info, .str-text-info, .ft, p",
                ".citeurl, cite",
            )
        }
        return """
            (() => {
              const clean = value => (value || '').replace(/\s+/g, ' ').trim();
              const first = (root, selector) => { try { return root.querySelector(selector); } catch (_) { return null; } };
              const containers = Array.from(document.querySelectorAll(${jsQuote(containers)}));
              const items = [];
              const seen = new Set();
              const push = root => {
                let titleNode = first(root, ${jsQuote(titleLinks)});
                let anchor = titleNode && titleNode.tagName === 'A' ? titleNode : titleNode && titleNode.closest('a[href]');
                if (!anchor && titleNode) anchor = first(titleNode, 'a[href]');
                const title = clean(titleNode && titleNode.textContent);
                const url = anchor && anchor.href || '';
                if (!title || !/^https?:\/\//i.test(url) || seen.has(url)) return;
                seen.add(url);
                items.push({
                  title,
                  url,
                  snippet: clean((first(root, ${jsQuote(snippets)}) || {}).textContent),
                  displayUrl: clean((first(root, ${jsQuote(displayUrls)}) || {}).textContent)
                });
              };
              containers.forEach(push);
              if (!items.length) {
                Array.from(document.querySelectorAll('a[href]')).forEach(anchor => {
                  const heading = first(anchor, 'h2, h3, h4');
                  if (!heading) return;
                  let root = anchor;
                  for (let i = 0; i < 4 && root.parentElement; i++) root = root.parentElement;
                  push(root);
                });
              }
              return JSON.stringify({ version: 1, pageUrl: location.href, items: items.slice(0, 20) });
            })()
        """.trimIndent()
    }

    private fun normalizeResultUrl(engine: SearchEngine, rawUrl: String): String? {
        val initial = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        if (initial.scheme?.lowercase() !in setOf("http", "https") || initial.host.isNullOrBlank()) return null
        val unwrapped = when (engine) {
            SearchEngine.GOOGLE -> unwrapQueryRedirect(initial, setOf("q", "url"))
            SearchEngine.BING -> unwrapBingRedirect(initial)
            else -> initial
        }
        if (unwrapped.scheme?.lowercase() !in setOf("http", "https") || unwrapped.host.isNullOrBlank()) return null
        val host = runCatching { IDN.toASCII(unwrapped.host).lowercase() }.getOrNull() ?: return null
        // Rebuild from raw components: the multi-argument URI constructor re-quotes '%', which
        // double-encodes paths/queries that search pages emit pre-encoded. The fetcher only speaks
        // HTTPS on 443, so plain-http results are upgraded here instead of failing at read time.
        val port = unwrapped.port.takeIf { it != -1 && it != 80 && it != 443 }
        val rebuilt = buildString {
            append("https://").append(host)
            if (port != null) append(':').append(port)
            append(unwrapped.rawPath.orEmpty().ifBlank { "/" })
            stripTracking(unwrapped.rawQuery)?.let { append('?').append(it) }
        }
        return runCatching { URI(rebuilt).toASCIIString() }.getOrNull()
    }

    private fun unwrapQueryRedirect(uri: URI, names: Set<String>): URI {
        val host = uri.host?.lowercase().orEmpty()
        if (!host.endsWith("google.com") && !host.contains(".google.")) return uri
        if (uri.path != "/url") return uri
        val params = queryParameters(uri.rawQuery)
        return names.firstNotNullOfOrNull { params[it]?.let { value -> runCatching { URI(value) }.getOrNull() } } ?: uri
    }

    private fun unwrapBingRedirect(uri: URI): URI {
        if (!uri.host.orEmpty().lowercase().endsWith("bing.com") || !uri.path.startsWith("/ck/")) return uri
        val encoded = queryParameters(uri.rawQuery)["u"] ?: return uri
        if (!encoded.startsWith("a1")) return uri
        return runCatching {
            val payload = encoded.drop(2)
            val padding = "=".repeat((4 - payload.length % 4) % 4)
            URI(String(Base64.getUrlDecoder().decode(payload + padding), StandardCharsets.UTF_8))
        }.getOrDefault(uri)
    }

    private fun stripTracking(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val dropped = setOf("gclid", "fbclid", "msclkid", "ved")
        return rawQuery.split('&').filter { part ->
            val name = part.substringBefore('=').lowercase()
            !name.startsWith("utm_") && name !in dropped
        }.joinToString("&").ifBlank { null }
    }

    private fun queryParameters(rawQuery: String?): Map<String, String> = rawQuery.orEmpty().split('&')
        .mapNotNull { part ->
            if (part.isBlank()) return@mapNotNull null
            val name = URLDecoder.decode(part.substringBefore('='), StandardCharsets.UTF_8.name())
            val value = URLDecoder.decode(part.substringAfter('=', ""), StandardCharsets.UTF_8.name())
            name to value
        }.toMap()

    private fun canonicalDedupeKey(url: String): String = runCatching {
        val uri = URI(url)
        "${uri.host.lowercase()}${uri.path.trimEnd('/')}?${uri.query.orEmpty()}"
    }.getOrDefault(url)

    private fun sourceId(engine: SearchEngine, url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("${engine.name}:$url".toByteArray())
        return "src_" + digest.take(9).joinToString("") { "%02x".format(it) }
    }

    private fun jsQuote(value: String): String = buildString {
        append('\'')
        value.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '\'' -> append("\\'")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(char)
            }
        }
        append('\'')
    }

    private data class Selectors(
        val containers: String,
        val titleLinks: String,
        val snippets: String,
        val displayUrls: String,
    )
}

private fun Map<*, *>.string(key: String): String = this[key] as? String ?: ""
private fun String.cleanText(): String = replace(Regex("\\s+"), " ").trim()

private const val MOBILE_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/128.0.0.0 Safari/537.36"

/** m.baidu.com 只对移动浏览器输出正常结果页，桌面 UA 会被重定向回桌面版（撞验证码墙）。 */
private const val ANDROID_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/128.0.0.0 Mobile Safari/537.36"

/**
 * 移动版百度结果页与桌面版结构完全不同：每条结果是 .c-result 卡片，
 * 原始落地 URL 藏在 data-log 属性的 JSON 里（mu 字段），比解析 mlink 跳转链接可靠。
 */
private val BAIDU_MOBILE_SCRIPT = """
    (() => {
      const clean = value => (value || '').replace(/\s+/g, ' ').trim();
      const items = [];
      const seen = new Set();
      for (const card of Array.from(document.querySelectorAll('.c-result[data-log]'))) {
        try {
          const log = JSON.parse(card.getAttribute('data-log') || '{}');
          const url = log.mu || '';
          if (!/^https?:\/\//i.test(url) || seen.has(url)) continue;
          const titleNode = card.querySelector('.c-title-text, .c-title, [class*="title"]');
          const title = clean(titleNode && titleNode.textContent);
          if (!title) continue;
          seen.add(url);
          items.push({
            title,
            url,
            snippet: clean((card.querySelector('[class*="abstract"], [class*="summary"], .c-line-clamp3, .c-line-clamp2') || {}).textContent),
            displayUrl: clean((card.querySelector('.c-showurl, [class*="showurl"], [class*="site"], [class*="source"]') || {}).textContent)
          });
        } catch (_) {}
      }
      if (!items.length) {
        for (const anchor of Array.from(document.querySelectorAll('a[href^="http"]'))) {
          const heading = anchor.querySelector('h3, h4, [class*="title"]');
          if (!heading) continue;
          const url = anchor.href;
          const title = clean(heading.textContent);
          if (!title || seen.has(url)) continue;
          seen.add(url);
          items.push({ title, url, snippet: '', displayUrl: '' });
        }
      }
      return JSON.stringify({ version: 1, pageUrl: location.href, items: items.slice(0, 20) });
    })()
""".trimIndent()

/** Minimal JSON reader kept pure-JVM so WebView payload decoding has deterministic unit tests. */
private object MiniJson {
    fun parse(input: String): Any? = Reader(input).run {
        val value = value()
        whitespace()
        require(position == input.length) { "Trailing JSON content" }
        value
    }

    private class Reader(private val input: String) {
        var position: Int = 0

        fun value(): Any? {
            whitespace()
            require(position < input.length) { "Unexpected end of JSON" }
            return when (input[position]) {
                '"' -> string()
                '{' -> objectValue()
                '[' -> arrayValue()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> number()
            }
        }

        fun whitespace() { while (position < input.length && input[position].isWhitespace()) position++ }

        private fun objectValue(): Map<String, Any?> {
            position++
            val result = linkedMapOf<String, Any?>()
            whitespace()
            if (take('}')) return result
            while (true) {
                whitespace()
                val key = string()
                whitespace(); require(take(':')) { "Expected ':'" }
                result[key] = value()
                whitespace()
                if (take('}')) return result
                require(take(',')) { "Expected ','" }
            }
        }

        private fun arrayValue(): List<Any?> {
            position++
            val result = mutableListOf<Any?>()
            whitespace()
            if (take(']')) return result
            while (true) {
                result += value()
                whitespace()
                if (take(']')) return result
                require(take(',')) { "Expected ','" }
            }
        }

        private fun string(): String {
            require(take('"')) { "Expected string" }
            return buildString {
                while (position < input.length) {
                    val char = input[position++]
                    when (char) {
                        '"' -> return@buildString
                        '\\' -> {
                            require(position < input.length) { "Broken escape" }
                            when (val escaped = input[position++]) {
                                '"', '\\', '/' -> append(escaped)
                                'b' -> append('\b')
                                'f' -> append('\u000C')
                                'n' -> append('\n')
                                'r' -> append('\r')
                                't' -> append('\t')
                                'u' -> {
                                    require(position + 4 <= input.length) { "Broken unicode escape" }
                                    append(input.substring(position, position + 4).toInt(16).toChar())
                                    position += 4
                                }
                                else -> error("Unknown escape: $escaped")
                            }
                        }
                        else -> append(char)
                    }
                }
            }
        }

        private fun number(): Number {
            val start = position
            while (position < input.length && input[position] in "-+0123456789.eE") position++
            val token = input.substring(start, position)
            return token.toLongOrNull() ?: token.toDouble()
        }

        private fun <T> literal(token: String, value: T): T {
            require(input.startsWith(token, position)) { "Invalid JSON token" }
            position += token.length
            return value
        }

        private fun take(expected: Char): Boolean =
            if (position < input.length && input[position] == expected) { position++; true } else false
    }
}
