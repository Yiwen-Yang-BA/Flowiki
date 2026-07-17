package com.feng.suixinji.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlEvidenceExtractorTest {
    @Test
    fun extractsReadableBlocksAndDropsScriptsNavigationAndCookieNoise() {
        val html = """
            <!doctype html><html><head><title>Article &amp; Notes</title>
            <script>window.secret = 'do not include';</script></head><body>
            <nav><a href="/a">Home</a><a href="/b">Products</a></nav>
            <div class="cookie-consent">Accept every cookie immediately</div>
            <article>
              <h1>Local web research</h1>
              <p>This paragraph contains enough useful article text to become trustworthy evidence for the answer.</p>
              <p>It preserves entities such as 5 &lt; 6 and Chinese punctuation。This is the second factual paragraph.</p>
            </article>
            <footer>Copyright and unrelated links</footer>
            </body></html>
        """.trimIndent()

        val result = HtmlEvidenceExtractor.extract(html, "src_test")

        assertEquals("Article & Notes", result.title)
        assertTrue(result.text.contains("This paragraph contains enough useful article text"))
        assertTrue(result.text.contains("5 < 6"))
        assertFalse(result.text.contains("window.secret"))
        assertFalse(result.text.contains("Accept every cookie"))
        assertFalse(result.text.contains("Copyright"))
        assertTrue(result.blocks.isNotEmpty())
        result.blocks.forEachIndexed { index, block ->
            assertEquals(index, block.index)
            assertEquals("src_test:B${index + 1}", block.id)
            assertEquals(block.text, result.text.substring(block.charStart, block.charEnd))
        }
    }

    @Test
    fun splitsLongTextIntoBoundedLocatableEvidence() {
        val paragraph = buildString { repeat(260) { append("Sentence $it has useful evidence. ") } }
        val result = HtmlEvidenceExtractor.extract("<main><h2>Heading</h2><p>$paragraph</p></main>", "src_long")

        assertTrue(result.blocks.size > 1)
        assertTrue(result.blocks.all { it.text.length <= 2_000 })
        assertTrue(result.blocks.all { it.heading == "Heading" })
    }
}
