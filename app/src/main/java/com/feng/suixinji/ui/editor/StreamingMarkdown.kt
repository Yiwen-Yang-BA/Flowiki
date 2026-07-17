@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.feng.suixinji.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.fillMaxSize
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

// Studio 配图占位符正则：匹配 ![alt](image_resolved:url1|url2...) 和 ![alt](image:query)
// 用于在 Markdown 解析前把图片拆出来，不依赖 Markdown 解析器是否能识别非标准 URL scheme。
private val AGENT_IMAGE_PATTERN = Regex(
    """!\[([^\]]*)\]\((image_resolved:[^)]+|image:[^)]+|image_query:[^)]+)\)"""
)

private data class MarkdownChunk(val text: String, val isImage: Boolean, val imageUrl: String = "", val alt: String = "")

private fun splitMarkdownByImages(markdown: String): List<MarkdownChunk> {
    if (markdown.isEmpty()) return emptyList()
    val chunks = mutableListOf<MarkdownChunk>()
    var lastIndex = 0
    for (match in AGENT_IMAGE_PATTERN.findAll(markdown)) {
        if (match.range.first > lastIndex) {
            val before = markdown.substring(lastIndex, match.range.first)
            if (before.isNotBlank()) chunks += MarkdownChunk(before, isImage = false)
        }
        chunks += MarkdownChunk(
            text = match.value,
            isImage = true,
            imageUrl = match.groupValues[2],
            alt = match.groupValues[1].ifBlank { "图片" },
        )
        lastIndex = match.range.last + 1
    }
    if (lastIndex < markdown.length) {
        val tail = markdown.substring(lastIndex)
        if (tail.isNotBlank()) chunks += MarkdownChunk(tail, isImage = false)
    }
    return chunks
}

@Composable
internal fun StreamingMarkdownContent(
    markdown: String,
    streaming: Boolean,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle? = null,
    contentColor: Color = Color.Unspecified,
    showStreamingIndicator: Boolean = true,
    allowImages: Boolean = true,
) {
    // 在 Markdown 解析前，先把 ![alt](image_resolved:...) 图片占位符拆出来。
    // 图片不走 Markdown 解析器（解析器无法处理非标准 URL scheme 和 | 分隔符），
    // 直接用 AgentImage 渲染（复用贴纸搜图的下载方式）。
    if (allowImages && AGENT_IMAGE_PATTERN.containsMatchIn(markdown)) {
        val chunks = remember(markdown) { splitMarkdownByImages(markdown) }
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            chunks.forEachIndexed { index, chunk ->
                key(index, chunk.text) {
                    if (chunk.isImage) {
                        AgentImage(
                            queryOrUrl = chunk.imageUrl,
                            alt = chunk.alt,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        StreamingMarkdownContent(
                            markdown = chunk.text,
                            streaming = streaming && index == chunks.lastIndex,
                            modifier = Modifier,
                            baseStyle = baseStyle,
                            contentColor = contentColor,
                            showStreamingIndicator = showStreamingIndicator,
                            allowImages = false, // 子文本块不再拆分图片
                        )
                    }
                }
            }
        }
        return
    }

    val engine = remember { IncrementalMarkdownEngine() }
    var snapshot by remember { mutableStateOf(MarkdownSnapshot(streaming = streaming)) }

    // Parsing and AST-to-render-model conversion are never performed in composition or on Main.
    // The old snapshot remains visible until the newest immutable tail patch is ready.
    LaunchedEffect(markdown, streaming) {
        val updated = withContext(Dispatchers.Default) { engine.update(markdown, streaming) }
        snapshot = updated
    }

    StreamingMarkdownContent(
        snapshot = snapshot,
        modifier = modifier,
        baseStyle = baseStyle,
        contentColor = contentColor,
        showStreamingIndicator = showStreamingIndicator,
        allowImages = allowImages,
    )
}

@Composable
internal fun StreamingMarkdownContent(
    snapshot: MarkdownSnapshot,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle? = null,
    contentColor: Color = Color.Unspecified,
    showStreamingIndicator: Boolean = true,
    allowImages: Boolean = true,
) {
    val bodyStyle = baseStyle ?: MaterialTheme.typography.bodyLarge
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        snapshot.blocks.forEachIndexed { index, block ->
            key(block.key) {
                StreamingMarkdownBlock(
                    block = block,
                    bodyStyle = bodyStyle,
                    baseStyle = baseStyle,
                    contentColor = contentColor,
                    activeTail = snapshot.streaming && index == snapshot.blocks.lastIndex,
                    allowImages = allowImages,
                )
            }
        }
        if (snapshot.streaming && showStreamingIndicator) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LoadingIndicator(Modifier.size(20.dp))
                Text("回答", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (snapshot.blocks.isEmpty()) {
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
internal fun StreamingMarkdownBlock(
    block: MarkdownRenderBlock,
    bodyStyle: TextStyle,
    baseStyle: TextStyle?,
    contentColor: Color,
    activeTail: Boolean,
    allowImages: Boolean = true,
) {
    val stableBodyStyle = bodyStyle.copy(
        lineBreak = if (activeTail) LineBreak.Simple else LineBreak.Paragraph,
    )
    val accentColor = if (contentColor == Color.Unspecified) MaterialTheme.colorScheme.primary else contentColor
    when (block) {
        is MarkdownRenderBlock.HeadingBlock -> MarkdownInlineText(
            inline = block.inline,
            style = if (baseStyle == null) when (block.level) {
                1 -> MaterialTheme.typography.headlineMedium
                2 -> MaterialTheme.typography.headlineSmall
                3 -> MaterialTheme.typography.titleLarge
                4 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleSmall
            } else baseStyle.copy(
                fontSize = baseStyle.fontSize * when (block.level) {
                    1 -> 1.65f
                    2 -> 1.45f
                    3 -> 1.28f
                    else -> 1.12f
                },
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier.fillMaxWidth(),
            color = contentColor,
        )

        is MarkdownRenderBlock.ParagraphBlock -> Column(Modifier.fillMaxWidth()) {
            if (allowImages) {
                val segments = remember(block.inline) { splitInlineForImages(block.inline) }
                segments.forEach { segment ->
                    when (segment) {
                        is ParagraphSegment.Text -> MarkdownInlineText(
                            inline = segment.inline,
                            style = stableBodyStyle,
                            modifier = Modifier.fillMaxWidth(),
                            color = contentColor,
                        )
                        is ParagraphSegment.Image -> AgentImage(
                            queryOrUrl = segment.link,
                            alt = segment.alt,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                MarkdownInlineText(
                    inline = block.inline,
                    style = stableBodyStyle,
                    modifier = Modifier.fillMaxWidth(),
                    color = contentColor,
                )
            }
        }

        is MarkdownRenderBlock.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            block.items.forEachIndexed { index, item ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val marker = when {
                        item.task -> if (item.checked) "☑" else "☐"
                        block.ordered -> "${block.startNumber + index}."
                        else -> "•"
                    }
                    Text(
                        marker,
                        style = stableBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = accentColor,
                    )
                    MarkdownInlineText(item.inline, stableBodyStyle, Modifier.weight(1f), contentColor)
                }
            }
        }

        is MarkdownRenderBlock.QuoteBlock -> Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
        ) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.width(4.dp).height(32.dp)
                        .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    block.children.forEachIndexed { index, child ->
                        key(child.key) {
                            StreamingMarkdownBlock(
                                child,
                                bodyStyle.copy(fontStyle = FontStyle.Italic),
                                baseStyle,
                                if (contentColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else contentColor,
                                activeTail && index == block.children.lastIndex,
                            )
                        }
                    }
                }
            }
        }

        is MarkdownRenderBlock.CodeBlock -> Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 0.dp,
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (block.language.isNotBlank()) {
                    Text(
                        block.language,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = block.source,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    style = stableBodyStyle.copy(fontFamily = FontFamily.Monospace),
                    color = contentColor,
                )
            }
        }

        is MarkdownRenderBlock.FlowchartBlock -> FlowchartMarkdown(
            result = block.result,
            source = block.source,
            activeTail = activeTail,
            modifier = Modifier.fillMaxWidth(),
            contentColor = contentColor,
        )

        is MarkdownRenderBlock.TableBlock -> SmartMarkdownTable(
            table = block,
            bodyStyle = bodyStyle,
            contentColor = contentColor,
            streaming = activeTail,
        )

        is MarkdownRenderBlock.MathBlock -> Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                MathFormula(
                    latex = block.latex,
                    block = true,
                    color = contentColor,
                )
            }
        }

        is MarkdownRenderBlock.RuleBlock -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

internal fun markdownBlockContentType(block: MarkdownRenderBlock): String = when (block) {
    is MarkdownRenderBlock.HeadingBlock -> "heading"
    is MarkdownRenderBlock.ParagraphBlock -> "paragraph"
    is MarkdownRenderBlock.ListBlock -> "list"
    is MarkdownRenderBlock.QuoteBlock -> "quote"
    is MarkdownRenderBlock.CodeBlock -> "code"
    is MarkdownRenderBlock.FlowchartBlock -> "flowchart"
    is MarkdownRenderBlock.TableBlock -> "table"
    is MarkdownRenderBlock.MathBlock -> "math"
    is MarkdownRenderBlock.RuleBlock -> "rule"
}

@Composable
private fun MarkdownInlineText(
    inline: MarkdownInline,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    breakKind: MarkdownCellKind? = null,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val highlightBackground = MaterialTheme.colorScheme.tertiaryContainer

    // 含有数学公式的 inline：用 FlowRow 把普通文本段和公式段按顺序混排。
    // 纯文本段保留 AnnotatedString 样式（粗体/斜体/链接等），公式段用原生引擎渲染。
    if (inline.spans.any { it.math != null }) {
        val segments = remember(inline) { splitInlineByMath(inline) }
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            segments.forEach { segment ->
                when (segment) {
                    is InlineSegment.Text -> {
                        val annotated = remember(
                            segment.inline,
                            linkColor,
                            codeBackground,
                            highlightBackground,
                            breakKind,
                        ) {
                            buildMarkdownAnnotated(
                                segment.inline,
                                linkColor,
                                codeBackground,
                                highlightBackground,
                                breakKind,
                            )
                        }
                        Text(
                            text = annotated,
                            style = style,
                            color = color,
                            modifier = Modifier.padding(end = 1.dp),
                        )
                    }
                    is InlineSegment.Math -> {
                        MathFormula(
                            latex = segment.latex,
                            color = color,
                            modifier = Modifier.padding(horizontal = 1.dp),
                        )
                    }
                }
            }
        }
        return
    }

    val annotated = remember(inline, linkColor, codeBackground, highlightBackground, breakKind) {
        buildMarkdownAnnotated(inline, linkColor, codeBackground, highlightBackground, breakKind)
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = if (textAlign == null) style else style.copy(textAlign = textAlign),
        color = color,
    )
}

/** 把含数学公式的 inline 拆成普通文本段和公式段，保持顺序。 */
private sealed class InlineSegment {
    data class Text(val inline: MarkdownInline) : InlineSegment()
    data class Math(val latex: String) : InlineSegment()
}

private fun splitInlineByMath(inline: MarkdownInline): List<InlineSegment> {
    val result = mutableListOf<InlineSegment>()
    var textBuffer = mutableListOf<MarkdownSpan>()
    inline.spans.forEach { span ->
        if (span.math != null) {
            if (textBuffer.isNotEmpty()) {
                result += InlineSegment.Text(MarkdownInline(textBuffer.toList()))
                textBuffer = mutableListOf()
            }
            result += InlineSegment.Math(span.math)
        } else {
            textBuffer += span
        }
    }
    if (textBuffer.isNotEmpty()) {
        result += InlineSegment.Text(MarkdownInline(textBuffer.toList()))
    }
    return result
}

private fun buildMarkdownAnnotated(
    inline: MarkdownInline,
    linkColor: Color,
    codeBackground: Color,
    highlightBackground: Color,
    breakKind: MarkdownCellKind?,
): AnnotatedString = buildAnnotatedString {
    inline.spans.forEach { span ->
        val transformed = if (breakKind == null) span.text
        else SmartTableWidthPlanner.withSafeBreakHints(span.text, breakKind)
        val style = SpanStyle(
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            textDecoration = when {
                span.strike && span.link != null -> TextDecoration.combine(
                    listOf(TextDecoration.LineThrough, TextDecoration.Underline),
                )
                span.strike -> TextDecoration.LineThrough
                span.link != null -> TextDecoration.Underline
                else -> null
            },
            fontFamily = if (span.code) FontFamily.Monospace else null,
            background = when {
                span.code -> codeBackground
                span.highlight -> highlightBackground
                else -> Color.Unspecified
            },
            color = if (span.link != null) linkColor else Color.Unspecified,
        )
        if (span.link != null) pushStringAnnotation("URL", span.link)
        pushStyle(style)
        append(transformed)
        pop()
        if (span.link != null) pop()
    }
}

@Composable
private fun SmartMarkdownTable(
    table: MarkdownRenderBlock.TableBlock,
    bodyStyle: TextStyle,
    contentColor: Color,
    streaming: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val textMeasurer = rememberTextMeasurer(cacheSize = 256)
        val viewportPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val paddingPx = with(density) { 20.dp.roundToPx() }
        val quantumPx = with(density) { 8.dp.roundToPx() }
        val fallbackMinPx = with(density) { 72.dp.roundToPx() }
        val absoluteMaxPx = with(density) { 360.dp.roundToPx() }
        val columnCount = maxOf(table.header.size, table.alignments.size, table.rows.maxOfOrNull { it.size } ?: 0)
        val maxCellPx = if (columnCount <= 1) viewportPx else min(absoluteMaxPx, (viewportPx * .62f).toInt())
        val settledRows = if (table.tailRowOpen && table.rows.isNotEmpty()) table.rows.dropLast(1) else table.rows

        val targetPlan = remember(
            table.key,
            table.widthRevision,
            viewportPx,
            bodyStyle,
            density.density,
            density.fontScale,
        ) {
            val emBody = max(1, ceil(textMeasurer.measure("M", style = bodyStyle).size.width.toDouble()).toInt())
            val emMonospace = max(1, ceil(textMeasurer.measure("M", style = bodyStyle.copy(fontFamily = FontFamily.Monospace)).size.width.toDouble()).toInt())
            val emBold = max(1, ceil(textMeasurer.measure("M", style = bodyStyle.copy(fontWeight = FontWeight.Bold)).size.width.toDouble()).toInt())

            val profiles = List(columnCount) { column ->
                val header = table.header.getOrElse(column) { MarkdownInline(emptyList()) }
                val candidates = buildList {
                    add(header)
                    addAll(
                        settledRows.mapNotNull { it.getOrNull(column) }
                            .sortedByDescending { estimatedVisualUnits(it.plainText) }
                            .take(TABLE_SAMPLE_LIMIT),
                    )
                }.distinctBy { it.plainText }
                val metrics = candidates.mapIndexed { sampleIndex, cell ->
                    measureCellMetric(
                        header = header.plainText,
                        inline = cell,
                        headerCell = sampleIndex == 0,
                        bodyStyle = bodyStyle,
                        maxCellPx = maxCellPx,
                        paddingPx = paddingPx,
                        textMeasurer = textMeasurer,
                        emBody = emBody,
                        emMonospace = emMonospace,
                        emBold = emBold,
                    )
                }
                SmartTableWidthPlanner.aggregate(metrics, fallbackMinPx, maxCellPx)
            }
            SmartTableWidthPlanner.allocate(profiles, viewportPx, quantumPx)
        }

        val stabilizer = remember(table.key, viewportPx) { TableWidthStabilizer() }
        val displayedPlan = remember(targetPlan, table.widthRevision, streaming) {
            stabilizer.resolve(targetPlan, streaming)
        }
        val widthSpec = if (streaming) snap<Dp>() else MaterialTheme.motionScheme.defaultSpatialSpec()
        val widths = List(displayedPlan.widthsPx.size) { index ->
            val target = with(density) { displayedPlan.widthsPx[index].toDp() }
            val animated by animateDpAsState(target, widthSpec, label = "markdownTableColumn$index")
            animated
        }
        val tableModifier = Modifier.fillMaxWidth().then(
            if (displayedPlan.horizontalScroll || displayedPlan.widthsPx.sum() > viewportPx) {
                Modifier.horizontalScroll(rememberScrollState())
            } else Modifier
        )
        Column(
            tableModifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
        ) {
            MarkdownTableRow(
                cells = table.header,
                headerCells = table.header,
                widths = widths,
                alignments = table.alignments,
                header = true,
                bodyStyle = bodyStyle,
                contentColor = contentColor,
                active = false,
            )
            table.rows.forEachIndexed { index, row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MarkdownTableRow(
                    cells = row,
                    headerCells = table.header,
                    widths = widths,
                    alignments = table.alignments,
                    header = false,
                    bodyStyle = bodyStyle,
                    contentColor = contentColor,
                    active = table.tailRowOpen && index == table.rows.lastIndex,
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<MarkdownInline>,
    headerCells: List<MarkdownInline>,
    widths: List<Dp>,
    alignments: List<MarkdownColumnAlignment>,
    header: Boolean,
    bodyStyle: TextStyle,
    contentColor: Color,
    active: Boolean,
) {
    Row(Modifier.background(if (header) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)) {
        widths.forEachIndexed { index, width ->
            val inline = cells.getOrElse(index) { MarkdownInline(emptyList()) }
            val kind = SmartTableWidthPlanner.classify(
                header = headerCells.getOrNull(index)?.plainText.orEmpty(),
                text = inline.plainText,
                codeStyled = inline.spans.any { it.code },
            )
            val alignment = when (alignments.getOrElse(index) { MarkdownColumnAlignment.None }) {
                MarkdownColumnAlignment.Left -> TextAlign.Start
                MarkdownColumnAlignment.Center -> TextAlign.Center
                MarkdownColumnAlignment.Right -> TextAlign.End
                MarkdownColumnAlignment.None -> if (kind == MarkdownCellKind.Number) TextAlign.End else TextAlign.Start
            }
            val lineStyle = bodyStyle.copy(
                fontWeight = if (header) FontWeight.Bold else bodyStyle.fontWeight,
                lineBreak = if (active) LineBreak.Simple else LineBreak.Paragraph,
                hyphens = if (!active && kind == MarkdownCellKind.Prose) Hyphens.Auto else Hyphens.None,
            )
            MarkdownInlineText(
                inline = inline,
                style = lineStyle,
                modifier = Modifier.width(width).padding(horizontal = 10.dp, vertical = 9.dp),
                color = contentColor,
                textAlign = alignment,
                breakKind = kind,
            )
        }
    }
}

private fun measureCellMetric(
    header: String,
    inline: MarkdownInline,
    headerCell: Boolean,
    bodyStyle: TextStyle,
    maxCellPx: Int,
    paddingPx: Int,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    emBody: Int,
    emMonospace: Int,
    emBold: Int,
): MarkdownCellMetric {
    val kind = SmartTableWidthPlanner.classify(header, inline.plainText, inline.spans.any { it.code })
    val display = SmartTableWidthPlanner.withSafeBreakHints(inline.plainText.ifBlank { " " }, kind)
    val style = bodyStyle.copy(
        fontWeight = if (headerCell) FontWeight.Bold else bodyStyle.fontWeight,
        fontFamily = if (kind == MarkdownCellKind.Code) FontFamily.Monospace else bodyStyle.fontFamily,
        lineBreak = LineBreak.Paragraph,
        hyphens = if (kind == MarkdownCellKind.Prose) Hyphens.Auto else Hyphens.None,
    )
    val natural = textMeasurer.measure(
        text = display,
        style = style,
        maxLines = 1,
        softWrap = false,
    ).size.width + paddingPx
    val em = when {
        kind == MarkdownCellKind.Code -> emMonospace
        headerCell -> emBold
        else -> emBody
    }
    val semanticMinimum = when (kind) {
        MarkdownCellKind.Cjk -> em * 4
        MarkdownCellKind.Number -> min(natural, em * 12)
        MarkdownCellKind.Url, MarkdownCellKind.Code -> em * 7
        MarkdownCellKind.Prose -> em * 6
        MarkdownCellKind.Mixed -> em * 5
    } + paddingPx
    val hardMin = min(natural, semanticMinimum).coerceAtMost(maxCellPx).coerceAtLeast(paddingPx + em * 2)
    val targetLines = when (kind) {
        MarkdownCellKind.Number -> 1
        MarkdownCellKind.Url, MarkdownCellKind.Code -> 3
        else -> 2
    }
    var preferred = max(hardMin, ceil(natural.toDouble() / targetLines).toInt()).coerceAtMost(maxCellPx)
    val available = (preferred - paddingPx).coerceAtLeast(em * 2)
    val measuredLines = textMeasurer.measure(
        text = display,
        style = style,
        softWrap = true,
        constraints = Constraints(maxWidth = available),
    ).lineCount
    if (measuredLines > targetLines) {
        preferred = min(maxCellPx, (preferred * min(1.8f, measuredLines.toFloat() / targetLines)).toInt())
    }
    val importance = when (kind) {
        MarkdownCellKind.Number -> 3.2f
        MarkdownCellKind.Cjk, MarkdownCellKind.Prose -> 1.5f
        MarkdownCellKind.Mixed -> 1.2f
        MarkdownCellKind.Url, MarkdownCellKind.Code -> .85f
    } * if (headerCell) 1.25f else 1f
    return MarkdownCellMetric(kind, hardMin, preferred, maxCellPx, importance)
}

private class TableWidthStabilizer {
    private var committed: MarkdownTableWidthPlan? = null

    fun resolve(target: MarkdownTableWidthPlan, streaming: Boolean): MarkdownTableWidthPlan {
        val previous = committed
        val resolved = if (!streaming || previous == null || previous.widthsPx.size != target.widthsPx.size) {
            target
        } else {
            val widths = target.widthsPx.mapIndexed { index, width -> max(width, previous.widthsPx[index]) }
            MarkdownTableWidthPlan(
                widthsPx = widths,
                horizontalScroll = target.horizontalScroll,
            )
        }
        committed = resolved
        return resolved
    }
}

private fun estimatedVisualUnits(text: String): Int = text.sumOf { char ->
    if (char.code in 0x3400..0x9FFF || char.code in 0x3040..0x30FF || char.code in 0xAC00..0xD7AF) 2 else 1
}

private const val TABLE_SAMPLE_LIMIT = 6

@Composable
internal fun AgentImage(
    queryOrUrl: String,
    alt: String,
    modifier: Modifier = Modifier
) {
    // 解析 image_resolved:url1|url2 格式（Studio 配图）
    val urls: List<String> = when {
        queryOrUrl.startsWith("image_resolved:", ignoreCase = true) -> {
            queryOrUrl.substring(15)
                .split(Regex("""\||%7C""", RegexOption.IGNORE_CASE))
                .map { it.trim() }
                .filter { it.startsWith("http") }
        }
        queryOrUrl.startsWith("http", ignoreCase = true) -> listOf(queryOrUrl)
        else -> emptyList()  // image:query 未解析，显示加载占位
    }

    if (urls.isEmpty()) {
        // 图片占位符尚未解析（流式输出中），显示 M3 Expressive 加载占位动画
        ImagePlaceholder(modifier, alt)
        return
    }

    if (urls.size == 1) {
        // 单张图片：直接渲染
        SingleImage(urls.first(), alt, modifier)
    } else {
        // 多张图片：使用 M3 Expressive Carousel
        ImageCarousel(urls, alt, modifier)
    }
}

/**
 * M3 Expressive 图片加载占位动画。
 * 流式输出过程中图片占位符尚未解析为 URL 时显示，给用户即时视觉反馈。
 */
@Composable
private fun ImagePlaceholder(modifier: Modifier = Modifier, alt: String = "") {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(vertical = 6.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        ImagePlaceholderContent(alt)
    }
}

/** 占位卡片的内部内容（加载指示器 + 文案），供占位卡和成图卡复用，切换时卡片几何不变。 */
@Composable
private fun ImagePlaceholderContent(alt: String) {
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LoadingIndicator(
                modifier = Modifier.size(32.dp),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                if (alt.isNotBlank()) "正在搜索“$alt”" else "正在搜索图片",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 图片就绪后淡入显示，避免下载完成的瞬间生硬地蹦出来。
 * [animate] 为 false 时直接显示（如列表回滚时命中内存缓存，不必再播动画）。
 */
@Composable
private fun FadeInAgentImage(
    bitmap: android.graphics.Bitmap,
    alt: String,
    animate: Boolean,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val alpha = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(bitmap) {
        alpha.animateTo(1f, animationSpec = tween(durationMillis = 600))
    }
    Box(modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = alt,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        overlay()
    }
}

/**
 * 图片内存缓存。避免 Compose 列表滚动时 item 被回收后 produceState 重新触发下载。
 * 使用 LRU 策略，缓存最近 32 张图片。
 */
private object ImageCache {
    private val cache = android.util.LruCache<String, android.graphics.Bitmap>(32)
    fun get(url: String): android.graphics.Bitmap? = cache.get(url)
    fun put(url: String, bitmap: android.graphics.Bitmap) {
        if (cache.get(url) == null) cache.put(url, bitmap)
    }
}

/**
 * 回答配图下载。与贴纸搜图 UnifiedImageSearchPanel.SearchResultImage 完全相同的下载方式：
 * URL.openStream() + BitmapFactory.decodeStream。贴纸页面已验证此方式可正常下载显示。
 * 下载结果存入 [ImageCache]，列表滚动时直接从缓存读取，避免重复网络请求。
 */
private fun fetchAgentImage(url: String): android.graphics.Bitmap? {
    ImageCache.get(url)?.let { return it }
    val bitmap = runCatching {
        java.net.URL(url).openStream().use { BitmapFactory.decodeStream(it) }
    }.getOrNull()
    if (bitmap != null) ImageCache.put(url, bitmap)
    return bitmap
}

@Composable
private fun SingleImage(url: String, alt: String, modifier: Modifier = Modifier) {
    // 初始值先用缓存（如果有），避免滚动时短暂闪烁加载占位；命中缓存时跳过淡入动画
    val cachedAtStart = remember(url) { ImageCache.get(url) != null }
    val bitmap by produceState<android.graphics.Bitmap?>(ImageCache.get(url), url) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { fetchAgentImage(url) }
        }
    }

    // 占位与成图共用同一张卡片：加载中显示占位动画，图片就绪后交叉淡入淡出，几何不跳变
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(vertical = 6.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        // Crossfade 让占位 fadeOut 与图片 fadeIn 交叉过渡，避免生硬瞬间替换
        Crossfade(
            targetState = bitmap,
            animationSpec = tween(durationMillis = 600),
            label = "agentImageCrossfade"
        ) { loaded ->
            if (loaded == null) {
                ImagePlaceholderContent(alt)
            } else {
                FadeInAgentImage(loaded, alt, animate = !cachedAtStart) {
                    // 底部渐变标签
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(alt, color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageCarousel(urls: List<String>, alt: String, modifier: Modifier = Modifier) {
    // 预加载所有图片，初始值先用缓存（如果有）；命中缓存的 item 跳过淡入动画
    val cachedAtStart = remember(urls) { urls.map { ImageCache.get(it) != null } }
    val bitmaps = urls.map { url ->
        produceState<android.graphics.Bitmap?>(ImageCache.get(url), url) {
            if (value == null) {
                value = withContext(Dispatchers.IO) { fetchAgentImage(url) }
            }
        }
    }

    val loadedBitmaps = bitmaps.map { it.value }.filterNotNull()
    // 全部未加载完成时显示占位动画（而非空白）
    if (loadedBitmaps.isEmpty()) {
        ImagePlaceholder(modifier, alt)
        return
    }

    HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { urls.size },
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(vertical = 6.dp),
        preferredItemWidth = 200.dp,
        itemSpacing = 8.dp
    ) { index ->
        val bmp = bitmaps[index].value
        if (bmp != null) {
            Box(
                Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge)
            ) {
                FadeInAgentImage(bmp, alt, animate = !cachedAtStart[index])
            }
        } else {
            // 单个 item 加载中，显示 M3 Expressive 进度指示器
            Box(
                Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun splitInlineForImages(inline: MarkdownInline): List<ParagraphSegment> {
    val segments = mutableListOf<ParagraphSegment>()
    val currentTextSpans = mutableListOf<MarkdownSpan>()

    fun flushText() {
        if (currentTextSpans.isNotEmpty()) {
            segments += ParagraphSegment.Text(MarkdownInline(currentTextSpans.toList()))
            currentTextSpans.clear()
        }
    }

    for (span in inline.spans) {
        val link = span.link.orEmpty()
        val isImage = link.startsWith("image_resolved:", ignoreCase = true) ||
                link.startsWith("image:", ignoreCase = true) ||
                link.startsWith("image_query:", ignoreCase = true) ||
                link.contains("#agent_img", ignoreCase = true) ||
                (link.startsWith("http", ignoreCase = true) && (
                    link.endsWith(".jpg", ignoreCase = true) ||
                    link.endsWith(".png", ignoreCase = true) ||
                    link.endsWith(".webp", ignoreCase = true) ||
                    link.endsWith(".jpeg", ignoreCase = true) ||
                    link.endsWith(".gif", ignoreCase = true)
                ))

        if (isImage) {
            flushText()
            segments += ParagraphSegment.Image(span.link!!, span.text.ifBlank { "图片" })
        } else {
            currentTextSpans += span
        }
    }
    flushText()
    return segments
}

private sealed interface ParagraphSegment {
    data class Text(val inline: MarkdownInline) : ParagraphSegment
    data class Image(val link: String, val alt: String) : ParagraphSegment
}
