package com.feng.suixinji.web

import java.security.MessageDigest

internal data class ExtractedDocument(
    val title: String,
    val text: String,
    val blocks: List<EvidenceBlock>,
    val contentHash: String,
)

/** Dependency-free HTML-to-evidence fallback. It can later be replaced by jsoup without changing models. */
internal object HtmlEvidenceExtractor {
    private const val MAX_TEXT_CHARS = 80_000
    private const val TARGET_BLOCK_CHARS = 1_200
    private const val MAX_BLOCK_CHARS = 2_000

    fun extract(html: String, sourceId: String, fallbackTitle: String = ""): ExtractedDocument {
        val tokenizer = HtmlTokenizer(html.take(2_200_000))
        val rawBlocks = tokenizer.parse()
        val title = tokenizer.title.clean().ifBlank { fallbackTitle.clean() }.take(400)
        val useful = rawBlocks
            .map { it.copy(text = it.text.clean()) }
            .filter { it.text.length >= 24 || it.tag.startsWith("h") }
            .filter { it.linkCharacters <= it.text.length * 0.68 || it.text.length >= 500 }
            .distinctBy { it.text.lowercase() }

        val chunks = mutableListOf<Pair<String?, String>>()
        var heading: String? = null
        var chunkHeading: String? = null
        val current = StringBuilder()

        fun flush() {
            val value = current.toString().trim()
            if (value.isNotEmpty()) chunks += chunkHeading to value
            current.clear()
            chunkHeading = null
        }

        useful.forEach { block ->
            if (block.tag in HEADING_TAGS) {
                flush()
                heading = block.text.take(300)
                return@forEach
            }
            if (current.isEmpty()) chunkHeading = heading
            if (current.isNotEmpty() && current.length + block.text.length + 2 > TARGET_BLOCK_CHARS) flush()
            if (block.text.length > MAX_BLOCK_CHARS) {
                flush()
                splitLongText(block.text, MAX_BLOCK_CHARS).forEach { chunks += heading to it }
            } else {
                if (current.isNotEmpty()) current.append("\n\n")
                current.append(block.text)
            }
        }
        flush()

        val textBuilder = StringBuilder()
        val evidence = mutableListOf<EvidenceBlock>()
        chunks.forEach { (blockHeading, content) ->
            if (textBuilder.length >= MAX_TEXT_CHARS) return@forEach
            val clipped = content.take(MAX_TEXT_CHARS - textBuilder.length)
            if (clipped.isBlank()) return@forEach
            if (textBuilder.isNotEmpty()) textBuilder.append("\n\n")
            val start = textBuilder.length
            textBuilder.append(clipped)
            val index = evidence.size
            evidence += EvidenceBlock(
                id = "$sourceId:B${index + 1}",
                sourceId = sourceId,
                index = index,
                heading = blockHeading,
                text = clipped,
                charStart = start,
                charEnd = textBuilder.length,
            )
        }
        val text = textBuilder.toString()
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return ExtractedDocument(title, text, evidence, hash)
    }

    fun extractPlainText(text: String, sourceId: String, fallbackTitle: String = ""): ExtractedDocument =
        extract("<title>${escapeHtml(fallbackTitle)}</title><main><p>${escapeHtml(text)}</p></main>", sourceId, fallbackTitle)

    private fun splitLongText(value: String, limit: Int): List<String> {
        val result = mutableListOf<String>()
        var rest = value.trim()
        while (rest.length > limit) {
            val preferred = rest.lastIndexOfAny(charArrayOf('。', '！', '？', '.', '!', '?', '\n'), limit)
            val split = if (preferred >= limit / 2) preferred + 1 else limit
            result += rest.substring(0, split).trim()
            rest = rest.substring(split).trim()
        }
        if (rest.isNotEmpty()) result += rest
        return result
    }

    private fun escapeHtml(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4")
}

private data class RawTextBlock(
    val tag: String,
    val text: String,
    val linkCharacters: Int,
)

/** A bounded, forgiving tokenizer; it never executes markup and ignores script/navigation regions. */
private class HtmlTokenizer(private val html: String) {
    var title: String = ""
        private set

    private data class Frame(val tag: String, val suppressed: Boolean, val link: Boolean)

    private val frames = ArrayDeque<Frame>()
    private val blocks = mutableListOf<RawTextBlock>()
    private val text = StringBuilder()
    private var activeTag = "p"
    private var linkedChars = 0
    private var inTitle = false
    private val titleText = StringBuilder()

    fun parse(): List<RawTextBlock> {
        var cursor = 0
        while (cursor < html.length) {
            val tagStart = html.indexOf('<', cursor)
            if (tagStart < 0) {
                appendText(html.substring(cursor))
                break
            }
            if (tagStart > cursor) appendText(html.substring(cursor, tagStart))
            if (html.startsWith("<!--", tagStart)) {
                cursor = html.indexOf("-->", tagStart + 4).let { if (it < 0) html.length else it + 3 }
                continue
            }
            val tagEnd = findTagEnd(tagStart + 1)
            if (tagEnd < 0) break
            consumeTag(html.substring(tagStart + 1, tagEnd))
            cursor = tagEnd + 1
        }
        flush()
        title = decodeEntities(titleText.toString()).clean()
        return blocks
    }

    private fun consumeTag(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed[0] == '!' || trimmed[0] == '?') return
        val closing = trimmed.startsWith('/')
        val content = if (closing) trimmed.drop(1).trimStart() else trimmed
        val name = content.takeWhile { it.isLetterOrDigit() }.lowercase()
        if (name.isBlank()) return

        if (closing) {
            if (name in BLOCK_TAGS || name in HEADING_TAGS) flush()
            if (name == "title") inTitle = false
            while (frames.isNotEmpty()) {
                val popped = frames.removeLast()
                if (popped.tag == name) break
            }
            return
        }

        if (name in BLOCK_TAGS || name in HEADING_TAGS) {
            flush()
            activeTag = name
        }
        if (name == "br") flush()
        if (name == "title") inTitle = true

        val parentSuppressed = frames.lastOrNull()?.suppressed == true
        val attributes = content.drop(name.length)
        val semanticNoise = ATTRIBUTE_VALUE.findAll(attributes).any { match ->
            match.groupValues[2].lowercase().split(Regex("[^a-z0-9]+"))
                .any { token -> token in NOISE_TOKENS }
        }
        val suppressed = parentSuppressed || name in SUPPRESSED_TAGS || semanticNoise
        if (name !in VOID_TAGS) frames.addLast(Frame(name, suppressed, name == "a" || frames.lastOrNull()?.link == true))
    }

    private fun appendText(raw: String) {
        if (raw.isBlank()) return
        val decoded = decodeEntities(raw)
        if (inTitle) titleText.append(decoded)
        if (frames.lastOrNull()?.suppressed == true) return
        val normalized = decoded.replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return
        if (text.isNotEmpty() && !text.last().isWhitespace() && !normalized.first().isWhitespace()) text.append(' ')
        text.append(normalized)
        if (frames.lastOrNull()?.link == true) linkedChars += normalized.length
    }

    private fun flush() {
        val value = text.toString().clean()
        if (value.isNotEmpty()) blocks += RawTextBlock(activeTag, value, linkedChars)
        text.clear()
        linkedChars = 0
        activeTag = "p"
    }

    private fun findTagEnd(from: Int): Int {
        var quote: Char? = null
        for (index in from until html.length) {
            val char = html[index]
            if (quote == null && (char == '\'' || char == '"')) quote = char
            else if (quote == char) quote = null
            else if (quote == null && char == '>') return index
        }
        return -1
    }

    companion object {
        private val BLOCK_TAGS = setOf(
            "p", "div", "section", "article", "main", "li", "blockquote", "pre", "td", "th", "dt", "dd",
        )
        private val HEADING_TAGS = setOf("h1", "h2", "h3", "h4")
        private val VOID_TAGS = setOf("br", "hr", "img", "meta", "link", "input", "source", "area", "base", "embed", "wbr")
        private val SUPPRESSED_TAGS = setOf(
            "head", "script", "style", "noscript", "svg", "canvas", "template", "iframe", "form", "nav", "footer", "aside", "menu", "dialog",
        )
        private val NOISE_TOKENS = setOf(
            "cookie", "consent", "advert", "advertisement", "sidebar", "navigation", "breadcrumb", "related", "share",
            "sharing", "comment", "comments", "recommend", "recommendation", "popup", "modal", "newsletter", "login", "signup",
        )
        private val ATTRIBUTE_VALUE = Regex("(?:class|id|role)\\s*=\\s*(['\"])(.*?)\\1", RegexOption.IGNORE_CASE)
    }
}

private fun decodeEntities(value: String): String = buildString(value.length) {
    var cursor = 0
    ENTITY.findAll(value).forEach { match ->
        append(value, cursor, match.range.first)
        append(decodeEntity(match.groupValues[1]))
        cursor = match.range.last + 1
    }
    append(value, cursor, value.length)
}

private fun decodeEntity(name: String): String = when {
    name.startsWith("#x", true) -> name.drop(2).toIntOrNull(16)?.let(::codePoint) ?: "&$name;"
    name.startsWith('#') -> name.drop(1).toIntOrNull()?.let(::codePoint) ?: "&$name;"
    else -> NAMED_ENTITIES[name.lowercase()] ?: "&$name;"
}

private fun codePoint(value: Int): String = runCatching { String(Character.toChars(value)) }.getOrDefault("")

private fun String.clean(): String = replace('\u00A0', ' ').replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
    .replace(Regex(" *\\n+ *"), "\n").trim()

private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]+);")
private val NAMED_ENTITIES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "copy" to "©", "reg" to "®", "trade" to "™", "ndash" to "–", "mdash" to "—", "hellip" to "…",
    "laquo" to "«", "raquo" to "»", "middot" to "·",
)
