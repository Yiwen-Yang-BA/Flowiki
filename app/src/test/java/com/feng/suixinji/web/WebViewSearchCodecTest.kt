package com.feng.suixinji.web

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewSearchCodecTest {
    @Test
    fun requestEncodesQueryAndRejectsSpoofedNavigationHosts() {
        val request = WebViewSearchCodec.request(SearchEngine.BAIDU, "Android 手写")

        // 百度走移动版 m.baidu.com：桌面版对无 Cookie 访问直接弹验证码墙
        assertTrue(request.url.startsWith("https://m.baidu.com/s?"))
        assertTrue(request.url.contains("word=Android+%E6%89%8B%E5%86%99"))
        assertTrue(request.isAllowedMainFrameUrl("https://m.baidu.com/s?word=x"))
        assertFalse(request.isAllowedMainFrameUrl("https://baidu.com.attacker.example/s"))
        assertFalse(request.isAllowedMainFrameUrl("http://www.baidu.com/s"))
        assertTrue(request.extractionScript.contains("items.slice(0, 20)"))
    }

    @Test
    fun decodeHandlesEvaluateJavascriptQuotingUnwrapsGoogleAndDeduplicates() {
        val destination = "https://example.com/story?a=1&utm_source=test#section"
        val redirect = "https://www.google.com/url?q=" +
            URLEncoder.encode(destination, StandardCharsets.UTF_8.name())
        val payload = """{"items":[
          {"title":"  Example   story ","url":"$redirect","snippet":" useful   answer ","displayUrl":"example.com"},
          {"title":"Duplicate","url":"https://example.com/story?a=1","snippet":"same"},
          {"title":"Bad","url":"javascript:alert(1)","snippet":"bad"}
        ]}""".trimIndent()

        val hits = WebViewSearchCodec.decode(SearchEngine.GOOGLE, "query", quoteJson(payload))

        assertEquals(1, hits.size)
        assertEquals("Example story", hits.single().title)
        assertEquals("useful answer", hits.single().snippet)
        assertEquals("https://example.com/story?a=1", hits.single().url)
        assertEquals(1, hits.single().rank)
        assertTrue(hits.single().sourceId.startsWith("src_"))
    }

    @Test
    fun decodeUnwrapsBingBase64Redirect() {
        val target = "https://developer.android.com/develop/ui/compose"
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(target.toByteArray())
        val redirect = "https://www.bing.com/ck/a?u=a1$encoded"
        val payload = """{"items":[{"title":"Android","url":"$redirect","snippet":"Docs"}]}"""

        val hit = WebViewSearchCodec.decode(SearchEngine.BING, "android", payload).single()

        assertEquals(target, hit.url)
    }

    @Test
    fun decodeKeepsPercentEncodingAndUpgradesPlainHttpResults() {
        val encodedPath = "http://example.com/%E6%96%B0%E9%97%BB/story?wd=%E8%80%81%E4%B9%A1%E9%B8%A1&utm_source=x"
        val payload = """{"items":[{"title":"Encoded","url":"$encodedPath","snippet":"s"}]}"""

        val hit = WebViewSearchCodec.decode(SearchEngine.BAIDU, "q", payload).single()

        assertEquals("https://example.com/%E6%96%B0%E9%97%BB/story?wd=%E8%80%81%E4%B9%A1%E9%B8%A1", hit.url)
    }

    private fun quoteJson(value: String): String = buildString(value.length + 2) {
        append('"')
        value.forEach { character ->
            when (character) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(character)
            }
        }
        append('"')
    }
}
