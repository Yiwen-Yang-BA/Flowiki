package com.feng.suixinji.ui.editor
import com.hrm.markdown.parser.ast.Abbreviation
import com.hrm.markdown.parser.ast.Autolink
import com.hrm.markdown.parser.ast.BlockQuote
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.Emoji
import com.hrm.markdown.parser.ast.Emphasis
import com.hrm.markdown.parser.ast.EscapedChar
import com.hrm.markdown.parser.ast.DiagramBlock
import com.hrm.markdown.parser.ast.FencedCodeBlock
import com.hrm.markdown.parser.ast.Figure
import com.hrm.markdown.parser.ast.HardLineBreak
import com.hrm.markdown.parser.ast.Heading
import com.hrm.markdown.parser.ast.Highlight
import com.hrm.markdown.parser.ast.HtmlEntity
import com.hrm.markdown.parser.ast.Image
import com.hrm.markdown.parser.ast.IndentedCodeBlock
import com.hrm.markdown.parser.ast.InlineCode
import com.hrm.markdown.parser.ast.InlineMath
import com.hrm.markdown.parser.ast.LeafNode
import com.hrm.markdown.parser.ast.Link
import com.hrm.markdown.parser.ast.ListBlock
import com.hrm.markdown.parser.ast.ListItem
import com.hrm.markdown.parser.ast.MathBlock
import com.hrm.markdown.parser.ast.Node
import com.hrm.markdown.parser.ast.Paragraph
import com.hrm.markdown.parser.ast.SetextHeading
import com.hrm.markdown.parser.ast.SoftLineBreak
import com.hrm.markdown.parser.ast.Strikethrough
import com.hrm.markdown.parser.ast.StrongEmphasis
import com.hrm.markdown.parser.ast.Table
import com.hrm.markdown.parser.ast.TableBody
import com.hrm.markdown.parser.ast.TableCell
import com.hrm.markdown.parser.ast.TableHead
import com.hrm.markdown.parser.ast.TableRow
import com.hrm.markdown.parser.ast.Text
import com.hrm.markdown.parser.ast.ThematicBreak
import com.hrm.markdown.parser.core.SourceText
import com.hrm.markdown.parser.inline.InlineParser
import com.hrm.markdown.parser.streaming.StreamingParser
import androidx.compose.runtime.Immutable
import java.util.LinkedHashMap

@Immutable
internal data class MarkdownSnapshot(
    val blocks: List<MarkdownRenderBlock> = emptyList(),
    val streaming: Boolean = false,
)

@Immutable
internal data class MarkdownSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val code: Boolean = false,
    val highlight: Boolean = false,
    val link: String? = null,
    /** 非空时表示这是一个数学公式 span（LaTeX 源码），渲染时走原生公式引擎而非普通 Text。 */
    val math: String? = null,
)

@Immutable
internal data class MarkdownInline(val spans: List<MarkdownSpan>) {
    val plainText: String by lazy(LazyThreadSafetyMode.NONE) { spans.joinToString(separator = "") { it.text } }
}

@Immutable
internal sealed interface MarkdownRenderBlock {
    val key: String
    val revision: Long

    @Immutable
    data class HeadingBlock(
        override val key: String,
        override val revision: Long,
        val level: Int,
        val inline: MarkdownInline,
    ) : MarkdownRenderBlock

    @Immutable
    data class ParagraphBlock(
        override val key: String,
        override val revision: Long,
        val inline: MarkdownInline,
    ) : MarkdownRenderBlock

    @Immutable
    data class ListBlock(
        override val key: String,
        override val revision: Long,
        val ordered: Boolean,
        val startNumber: Int,
        val items: List<MarkdownListItem>,
    ) : MarkdownRenderBlock

    @Immutable
    data class QuoteBlock(
        override val key: String,
        override val revision: Long,
        val children: List<MarkdownRenderBlock>,
    ) : MarkdownRenderBlock

    @Immutable
    data class CodeBlock(
        override val key: String,
        override val revision: Long,
        val language: String,
        val source: String,
    ) : MarkdownRenderBlock

    @Immutable
    data class FlowchartBlock(
        override val key: String,
        override val revision: Long,
        val source: String,
        val result: FlowchartParseResult,
    ) : MarkdownRenderBlock

    @Immutable
    data class TableBlock(
        override val key: String,
        override val revision: Long,
        val header: List<MarkdownInline>,
        val rows: List<List<MarkdownInline>>,
        val alignments: List<MarkdownColumnAlignment>,
        val tailRowOpen: Boolean,
        val widthRevision: Long,
    ) : MarkdownRenderBlock

    @Immutable
    data class RuleBlock(
        override val key: String,
        override val revision: Long,
    ) : MarkdownRenderBlock

    @Immutable
    data class MathBlock(
        override val key: String,
        override val revision: Long,
        val latex: String,
    ) : MarkdownRenderBlock
}

@Immutable
internal data class MarkdownListItem(
    val inline: MarkdownInline,
    val task: Boolean,
    val checked: Boolean,
)

internal enum class MarkdownColumnAlignment { Left, Center, Right, None }

/**
 * Append-only parser adapter used by Compose. The third-party AST never crosses the dispatcher
 * boundary: every update is copied into small immutable render models, while unchanged blocks are
 * reused by stable key + content hash.
 */
internal class IncrementalMarkdownEngine {
    private val parser = StreamingParser(appendCoalesceThreshold = 0)
    private var streamActive = false
    private var previousLength = 0
    private var previousTail = ""
    private var sourceEndsWithLineBreak = false
    private var previousEntries: List<BlockEntry> = emptyList()
    private var previousReferenceRevision = Long.MIN_VALUE
    private val blockCache = object : LinkedHashMap<BlockCacheKey, MarkdownRenderBlock>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<BlockCacheKey, MarkdownRenderBlock>?): Boolean =
            size > 512
    }
    private val cellInlineCache = object : LinkedHashMap<CellCacheKey, MarkdownInline>(128, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CellCacheKey, MarkdownInline>?): Boolean =
            size > 1_024
    }

    @Synchronized
    fun update(markdown: String, streaming: Boolean): MarkdownSnapshot {
        val appendOnly = canAppend(markdown)
        val document = when {
            streaming && (!streamActive || !appendOnly) -> {
                resetMappedPrefix()
                parser.beginStream()
                if (markdown.isNotEmpty()) parser.append(markdown) else parser.document
            }
            streaming -> {
                if (markdown.length > previousLength) parser.append(markdown.substring(previousLength))
                else parser.document
            }
            streamActive && appendOnly -> {
                if (markdown.length > previousLength) parser.append(markdown.substring(previousLength))
                parser.endStream()
            }
            else -> {
                resetMappedPrefix()
                parser.fullParse(markdown)
            }
        }

        streamActive = streaming
        previousLength = markdown.length
        previousTail = markdown.takeLast(TAIL_GUARD_LENGTH)
        sourceEndsWithLineBreak = markdown.endsWith('\n') || markdown.endsWith('\r')
        return mapDocument(document, streaming, sourceEndsWithLineBreak)
    }

    @Synchronized
    fun beginStream(): MarkdownSnapshot {
        resetMappedPrefix()
        parser.beginStream()
        streamActive = true
        previousLength = 0
        previousTail = ""
        sourceEndsWithLineBreak = false
        return mapDocument(parser.document, streaming = true, sourceEndsWithLineBreak = false)
    }

    @Synchronized
    fun appendChunk(chunk: String): MarkdownSnapshot {
        check(streamActive) { "beginStream() must be called before appendChunk()" }
        if (chunk.isNotEmpty()) {
            parser.append(chunk)
            previousLength += chunk.length
            previousTail = (previousTail + chunk).takeLast(TAIL_GUARD_LENGTH)
            sourceEndsWithLineBreak = chunk.endsWith('\n') || chunk.endsWith('\r')
        }
        return mapDocument(parser.document, streaming = true, sourceEndsWithLineBreak)
    }

    @Synchronized
    fun finishStream(): MarkdownSnapshot {
        if (!streamActive) return mapDocument(parser.document, streaming = false, sourceEndsWithLineBreak)
        val document = parser.endStream()
        streamActive = false
        return mapDocument(document, streaming = false, sourceEndsWithLineBreak)
    }

    private fun canAppend(markdown: String): Boolean {
        if (markdown.length < previousLength) return false
        if (previousLength == 0 || previousTail.isEmpty()) return true
        val start = previousLength - previousTail.length
        return start >= 0 && markdown.regionMatches(start, previousTail, 0, previousTail.length)
    }

    private fun mapDocument(document: Document, streaming: Boolean, sourceEndsWithLineBreak: Boolean): MarkdownSnapshot {
        val nodes = document.children
        val referenceRevision = document.linkDefinitions.entries
            .sortedBy { it.key }
            .fold(1L) { hash, entry -> 31L * hash + entry.key.hashCode() + entry.value.destination.hashCode() }
        val maxReusable = minOf((previousEntries.size - 1).coerceAtLeast(0), nodes.size)
        val reuseCount = if (
            maxReusable > 0 && referenceRevision == previousReferenceRevision
        ) {
            val anchorIndex = maxReusable - 1
            val anchorNode = nodes[anchorIndex]
            val previous = previousEntries[anchorIndex]
            if (
                previous.key == blockKey(anchorNode, anchorIndex) &&
                previous.hash == anchorNode.contentHash &&
                !previous.openTail
            ) maxReusable else 0
        } else 0

        val entries = ArrayList<BlockEntry>(nodes.size)
        if (reuseCount > 0) entries.addAll(previousEntries.subList(0, reuseCount))
        for (index in reuseCount until nodes.size) {
            val node = nodes[index]
            val isOpenTail = streaming && index == nodes.lastIndex && !sourceEndsWithLineBreak
            val key = blockKey(node, index)
            val cacheKey = BlockCacheKey(key, node.contentHash, isOpenTail, referenceRevision)
            val block = blockCache[cacheKey] ?: mapBlock(
                node,
                key,
                isOpenTail,
                document,
                parser.sourceText,
                referenceRevision,
            )?.also { blockCache[cacheKey] = it }
            entries += BlockEntry(key, node.contentHash, isOpenTail, block)
        }
        previousEntries = entries
        previousReferenceRevision = referenceRevision
        return MarkdownSnapshot(entries.mapNotNull(BlockEntry::block), streaming)
    }

    private fun mapBlock(
        node: Node,
        key: String,
        isOpenTail: Boolean,
        document: Document,
        sourceText: SourceText,
        referenceRevision: Long,
    ): MarkdownRenderBlock? = when (node) {
        is Heading -> MarkdownRenderBlock.HeadingBlock(key, node.contentHash, node.level, inline(node))
        is SetextHeading -> MarkdownRenderBlock.HeadingBlock(key, node.contentHash, node.level, inline(node))
        is Paragraph -> MarkdownRenderBlock.ParagraphBlock(key, node.contentHash, inline(node))
        is ThematicBreak -> MarkdownRenderBlock.RuleBlock(key, node.contentHash)
        is FencedCodeBlock -> if (isFlowchartFence(node.language)) {
            MarkdownRenderBlock.FlowchartBlock(
                key = key,
                revision = node.contentHash,
                source = node.literal,
                result = SafeFlowchartParser.parse(node.literal, node.language),
            )
        } else {
            MarkdownRenderBlock.CodeBlock(key, node.contentHash, node.language, node.literal)
        }
        is IndentedCodeBlock -> MarkdownRenderBlock.CodeBlock(key, node.contentHash, "", node.literal)
        // 解析库把 ```mermaid 等图表围栏解析成专门的 DiagramBlock（而非 FencedCodeBlock），
        // 不接这个分支它会掉进 LeafNode 兜底变成一段纯文本。
        is DiagramBlock -> if (isFlowchartFence(node.diagramType)) {
            MarkdownRenderBlock.FlowchartBlock(
                key = key,
                revision = node.contentHash,
                source = node.literal,
                result = SafeFlowchartParser.parse(node.literal, node.diagramType),
            )
        } else {
            MarkdownRenderBlock.CodeBlock(key, node.contentHash, node.diagramType, node.literal)
        }
        is MathBlock -> MarkdownRenderBlock.MathBlock(key, node.contentHash, cleanMathLiteral(node.literal))
        is BlockQuote -> MarkdownRenderBlock.QuoteBlock(
            key,
            node.contentHash,
            node.children.mapIndexedNotNull { index, child ->
                mapBlock(child, "$key/q$index", false, document, sourceText, referenceRevision)
            },
        )
        is ListBlock -> MarkdownRenderBlock.ListBlock(
            key = key,
            revision = node.contentHash,
            ordered = node.ordered,
            startNumber = node.startNumber,
            items = node.children.filterIsInstance<ListItem>().map {
                MarkdownListItem(inline(it), it.taskListItem, it.checked)
            },
        )
        is Table -> mapTable(node, key, isOpenTail, document, sourceText, referenceRevision)
        // 独立成段的 ![alt](url) 被解析为块级 Figure（不是行内 Image）。
        // 必须把 imageUrl 带进 span.link，渲染层才能识别 image_resolved:/https 图链并绘制图片；
        // 落进下面的 LeafNode 分支只会剩下 alt 文本。
        is Figure -> MarkdownRenderBlock.ParagraphBlock(
            key,
            node.contentHash,
            MarkdownInline(
                listOf(
                    MarkdownSpan(
                        text = node.caption.ifBlank { node.literal }.ifBlank { "图片" },
                        link = node.imageUrl,
                    ),
                ),
            ),
        )
        is ContainerNode -> {
            val content = inline(node)
            if (content.plainText.isBlank()) null
            else MarkdownRenderBlock.ParagraphBlock(key, node.contentHash, content)
        }
        is LeafNode -> {
            if (node.literal.isBlank()) null
            else MarkdownRenderBlock.ParagraphBlock(
                key,
                node.contentHash,
                MarkdownInline(listOf(MarkdownSpan(node.literal))),
            )
        }
    }

    private fun mapTable(
        node: Table,
        key: String,
        isOpenTail: Boolean,
        document: Document,
        sourceText: SourceText,
        referenceRevision: Long,
    ): MarkdownRenderBlock.TableBlock {
        val headRows = node.children.filterIsInstance<TableHead>()
            .flatMap { it.children.filterIsInstance<TableRow>() }
        val bodyRows = node.children.filterIsInstance<TableBody>()
            .flatMap { it.children.filterIsInstance<TableRow>() }
        val fallbackHeader = headRows.firstOrNull()?.cells().orEmpty()
        val fallbackRows = bodyRows.map { it.cells() }
        val rawLines = sourceLinesFor(node, sourceText)
        val inlineParser = InlineParser(document)
        val scannedHeader = rawLines.firstOrNull()?.let(::scanGfmTableRow)
            ?.map { parseTableCell(it, inlineParser, referenceRevision) }
        val scannedRows = if (rawLines.size >= 3) {
            rawLines.drop(2).filter { it.isNotBlank() }.map { raw ->
                scanGfmTableRow(raw).map { parseTableCell(it, inlineParser, referenceRevision) }
            }
        } else emptyList()
        val header = scannedHeader?.takeIf { it.isNotEmpty() } ?: fallbackHeader
        val rows = scannedRows.takeIf { it.isNotEmpty() } ?: fallbackRows
        // GFM defines the delimiter/header as the column contract. Extra body cells are ignored;
        // missing cells are padded. This also prevents one accidental pipe from expanding a table.
        val columnCount = maxOf(header.size, node.columnAlignments.size)
        fun normalized(row: List<MarkdownInline>) = List(columnCount) { row.getOrElse(it) { EMPTY_INLINE } }
        val normalizedHeader = normalized(header)
        val normalizedRows = rows.map(::normalized)
        val alignments = List(columnCount) { index ->
            when (node.columnAlignments.getOrElse(index) { Table.Alignment.NONE }) {
                Table.Alignment.LEFT -> MarkdownColumnAlignment.Left
                Table.Alignment.CENTER -> MarkdownColumnAlignment.Center
                Table.Alignment.RIGHT -> MarkdownColumnAlignment.Right
                Table.Alignment.NONE -> MarkdownColumnAlignment.None
            }
        }
        val settledRows = if (isOpenTail && normalizedRows.isNotEmpty()) normalizedRows.dropLast(1) else normalizedRows
        val widthRevision = fnv1a64(buildString {
            normalizedHeader.forEach { append(it.plainText).append('\u001f') }
            settledRows.forEach { row ->
                append('\u001e')
                row.forEach { append(it.plainText).append('\u001f') }
            }
        })
        return MarkdownRenderBlock.TableBlock(
            key = key,
            revision = node.contentHash,
            header = normalizedHeader,
            rows = normalizedRows,
            alignments = alignments,
            tailRowOpen = isOpenTail,
            widthRevision = widthRevision,
        )
    }

    private fun TableRow.cells(): List<MarkdownInline> =
        children.filterIsInstance<TableCell>().map(::inline)

    private fun sourceLinesFor(node: Table, sourceText: SourceText): List<String> {
        if (sourceText.lineCount == 0) return emptyList()
        val start = node.lineRange.startLine.coerceIn(0, sourceText.lineCount - 1)
        val end = node.lineRange.endLine.coerceIn(start + 1, sourceText.lineCount)
        return sourceText.linesContent(start, end)
    }

    private fun parseTableCell(
        raw: String,
        parser: InlineParser,
        referenceRevision: Long,
    ): MarkdownInline {
        val key = CellCacheKey(raw, referenceRevision)
        return cellInlineCache[key] ?: run {
            val holder = Paragraph()
            parser.parseInlines(raw, holder)
            inline(holder).also { cellInlineCache[key] = it }
        }
    }

    /** Splits only pipes outside code spans and escaped sequences. */
    private fun scanGfmTableRow(line: String): List<String> {
        val value = line.trim()
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        var codeFenceLength = 0
        while (index < value.length) {
            val char = value[index]
            when {
                char == '\\' && index + 1 < value.length -> {
                    current.append(char).append(value[index + 1])
                    index += 2
                }
                char == '`' -> {
                    var end = index + 1
                    while (end < value.length && value[end] == '`') end++
                    val runLength = end - index
                    current.append(value, index, end)
                    codeFenceLength = when {
                        codeFenceLength == 0 -> runLength
                        codeFenceLength == runLength -> 0
                        else -> codeFenceLength
                    }
                    index = end
                }
                char == '|' && codeFenceLength == 0 -> {
                    cells += current.toString().trim()
                    current.setLength(0)
                    index++
                }
                else -> {
                    current.append(char)
                    index++
                }
            }
        }
        cells += current.toString().trim()
        if (value.startsWith('|') && cells.isNotEmpty()) cells.removeAt(0)
        if (value.endsWith('|') && cells.isNotEmpty()) cells.removeAt(cells.lastIndex)
        return cells
    }

    private fun inline(node: ContainerNode): MarkdownInline {
        val output = mutableListOf<MarkdownSpan>()
        node.children.forEach { collectInline(it, InlineState(), output) }
        return MarkdownInline(mergeAdjacent(output))
    }

    private fun collectInline(node: Node, state: InlineState, output: MutableList<MarkdownSpan>) {
        when (node) {
            is Text -> output += state.span(node.literal)
            is SoftLineBreak, is HardLineBreak -> output += state.span("\n")
            is StrongEmphasis -> node.children.forEach { collectInline(it, state.copy(bold = true), output) }
            is Emphasis -> node.children.forEach { collectInline(it, state.copy(italic = true), output) }
            is Strikethrough -> node.children.forEach { collectInline(it, state.copy(strike = true), output) }
            is Highlight -> node.children.forEach { collectInline(it, state.copy(highlight = true), output) }
            is InlineCode -> output += state.copy(code = true).span(node.literal)
            is Link -> node.children.forEach { collectInline(it, state.copy(link = node.destination), output) }
            is Autolink -> output += state.copy(link = node.destination).span(node.literal)
            is Image -> {
                val alt = buildList {
                    node.children.forEach { child -> collectInline(child, state, this) }
                }.joinToString(separator = "") { it.text }.ifBlank { node.title ?: node.destination }
                output += state.copy(link = node.destination).span(alt)
            }
            is HtmlEntity -> output += state.span(node.resolved.ifBlank { node.literal })
            is EscapedChar -> output += state.span(node.literal)
            is Emoji -> output += state.span(node.unicode ?: node.literal)
            is InlineMath -> {
                val latex = cleanMathLiteral(node.literal)
                output += state.copy(math = latex).span(latex)
            }
            is Abbreviation -> output += state.span(node.literal)
            is ContainerNode -> node.children.forEach { collectInline(it, state, output) }
            is LeafNode -> output += state.span(node.literal)
        }
    }

    private fun mergeAdjacent(spans: List<MarkdownSpan>): List<MarkdownSpan> {
        if (spans.size < 2) return spans
        val merged = ArrayList<MarkdownSpan>(spans.size)
        spans.forEach { span ->
            val previous = merged.lastOrNull()
            if (previous != null && previous.copy(text = "") == span.copy(text = "")) {
                merged[merged.lastIndex] = previous.copy(text = previous.text + span.text)
            } else if (span.text.isNotEmpty()) {
                merged += span
            }
        }
        return merged
    }

    private fun blockKey(node: Node, index: Int): String =
        "${node.javaClass.simpleName}:${node.stableKey}:$index"

    private fun resetMappedPrefix() {
        previousEntries = emptyList()
        previousReferenceRevision = Long.MIN_VALUE
    }

    private data class BlockCacheKey(
        val key: String,
        val hash: Long,
        val openTail: Boolean,
        val referenceRevision: Long,
    )
    private data class BlockEntry(
        val key: String,
        val hash: Long,
        val openTail: Boolean,
        val block: MarkdownRenderBlock?,
    )
    private data class CellCacheKey(val raw: String, val referenceRevision: Long)

    private data class InlineState(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val strike: Boolean = false,
        val code: Boolean = false,
        val highlight: Boolean = false,
        val link: String? = null,
        val math: String? = null,
    ) {
        fun span(text: String) = MarkdownSpan(text, bold, italic, strike, code, highlight, link, math)
    }

    private companion object {
        const val TAIL_GUARD_LENGTH = 128
        val EMPTY_INLINE = MarkdownInline(emptyList())

        /**
         * 移除数学公式源码两端的 Markdown 定界符（$、$$、\(...\)、\[...\]），
         * 避免把 $ 本身传给 KaTeX 导致解析失败。
         */
        fun cleanMathLiteral(literal: String): String {
            val trimmed = literal.trim()
            return when {
                trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length >= 4 ->
                    trimmed.substring(2, trimmed.length - 2).trim()
                trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length >= 4 ->
                    trimmed.substring(2, trimmed.length - 2).trim()
                trimmed.startsWith("\\(") && trimmed.endsWith("\\)") && trimmed.length >= 4 ->
                    trimmed.substring(2, trimmed.length - 2).trim()
                trimmed.startsWith("$") && trimmed.endsWith("$") && trimmed.length >= 2 ->
                    trimmed.substring(1, trimmed.length - 1).trim()
                else -> trimmed
            }
        }

        fun fnv1a64(value: String): Long {
            var hash = -3750763034362895579L
            value.forEach { char ->
                hash = hash xor char.code.toLong()
                hash *= 1099511628211L
            }
            return hash
        }
    }
}
