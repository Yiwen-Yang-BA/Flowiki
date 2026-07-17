@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.feng.suixinji.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * A deliberately small, local-only Mermaid flowchart implementation.
 *
 * It never evaluates JavaScript, HTML, links, images, callbacks, or Mermaid init directives. The
 * accepted grammar is limited to flowchart/graph direction headers, common node shapes, common
 * edges, and optional edge labels. Unsupported or interactive directives fail closed and the UI
 * falls back to a readable source card.
 */

@Immutable
internal enum class FlowchartDirection { TopDown, BottomUp, LeftRight, RightLeft }

@Immutable
internal enum class FlowchartNodeShape { Rectangle, Rounded, Ellipse, Circle, Diamond }

@Immutable
internal enum class FlowchartEdgeStyle { Solid, Dashed, Thick }

@Immutable
internal data class FlowchartPoint(val x: Float, val y: Float)

@Immutable
internal data class FlowchartLayoutNode(
    val id: String,
    val label: String,
    val shape: FlowchartNodeShape,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
}

@Immutable
internal data class FlowchartLayoutEdge(
    val from: String,
    val to: String,
    val label: String,
    val style: FlowchartEdgeStyle,
    val directed: Boolean,
    val points: List<FlowchartPoint>,
    val labelPosition: FlowchartPoint,
)

@Immutable
internal data class FlowchartDiagram(
    val direction: FlowchartDirection,
    val nodes: List<FlowchartLayoutNode>,
    val edges: List<FlowchartLayoutEdge>,
    val width: Float,
    val height: Float,
)

@Immutable
internal sealed interface FlowchartParseResult {
    @Immutable
    data class Success(val diagram: FlowchartDiagram) : FlowchartParseResult

    @Immutable
    data class Failure(val message: String) : FlowchartParseResult
}

internal fun isFlowchartFence(language: String): Boolean {
    val token = language
        .trim()
        .removePrefix("{")
        .removePrefix(".")
        .substringBefore(' ')
        .substringBefore('\t')
        .removeSuffix("}")
        .lowercase()
    return token == "mermaid" || token == "flowchart"
}

internal object SafeFlowchartParser {
    private const val MAX_SOURCE_CHARS = 64 * 1024
    private const val MAX_LINES = 600
    private const val MAX_NODES = 150
    private const val MAX_EDGES = 300
    private const val MAX_LABEL_CHARS = 512

    private val headerPattern = Regex(
        """^(?:flowchart|graph)\s+(TD|TB|BT|LR|RL)\s*;?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val directionPattern = Regex("""^(TD|TB|BT|LR|RL)\s*;?\s*$""", RegexOption.IGNORE_CASE)
    private val localDirectionPattern = Regex(
        """^direction\s+(TD|TB|BT|LR|RL)\s*;?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val identifierPattern = Regex("""[A-Za-z0-9_][A-Za-z0-9_-]{0,63}""")
    private val ignoredStylePattern = Regex("""^(?:classDef|class|style|linkStyle)\b.*$""", RegexOption.IGNORE_CASE)
    private val forbiddenPattern = Regex("""^(?:click|callback|href)\b.*$""", RegexOption.IGNORE_CASE)
    private val htmlBreakPattern = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val htmlTagPattern = Regex("""<[^>]*>""")

    fun parse(source: String, fenceLanguage: String = "mermaid"): FlowchartParseResult {
        if (source.length > MAX_SOURCE_CHARS) return failure("流程图源码超过 64 KB 安全上限")
        val rawLines = source.lineSequence().toList()
        if (rawLines.size > MAX_LINES) return failure("流程图行数超过 $MAX_LINES 行安全上限")

        var direction = FlowchartDirection.TopDown
        var headerSeen = false
        var subgraphDepth = 0
        val nodes = LinkedHashMap<String, ParsedNode>()
        val edges = ArrayList<ParsedEdge>()

        fun register(node: ParsedNode): Boolean {
            val existing = nodes[node.id]
            if (existing == null && nodes.size >= MAX_NODES) return false
            nodes[node.id] = when {
                existing == null -> node
                node.explicit -> node
                else -> existing
            }
            return true
        }

        for ((lineIndex, rawLine) in rawLines.withIndex()) {
            val line = rawLine.trim().removeSuffix(";").trim()
            if (line.isEmpty() || line.startsWith("%%") && !line.startsWith("%%{")) continue

            val headerMatch = headerPattern.matchEntire(line)
            if (headerMatch != null) {
                direction = parseDirection(headerMatch.groupValues[1])
                headerSeen = true
                continue
            }

            if (!headerSeen && fenceLanguage.trim().lowercase().startsWith("flowchart")) {
                val directionMatch = directionPattern.matchEntire(line)
                if (directionMatch != null) {
                    direction = parseDirection(directionMatch.groupValues[1])
                    headerSeen = true
                    continue
                }
            }

            if (line.startsWith("%%{")) return failure("第 ${lineIndex + 1} 行包含被禁用的 Mermaid 初始化指令")
            if (forbiddenPattern.matches(line)) return failure("第 ${lineIndex + 1} 行包含被禁用的交互或链接指令")
            if (ignoredStylePattern.matches(line)) continue
            if (line.startsWith("subgraph", ignoreCase = true)) {
                subgraphDepth++
                continue
            }
            if (line.equals("end", ignoreCase = true)) {
                if (subgraphDepth > 0) subgraphDepth--
                continue
            }
            if (subgraphDepth > 0 && (directionPattern.matches(line) || localDirectionPattern.matches(line))) {
                // Mermaid allows a local direction inside subgraph. Group boxes are intentionally
                // not rendered by the safe subset, so the local layout hint is ignored as well.
                continue
            }

            val parsed = parseStatement(line)
                ?: return failure("第 ${lineIndex + 1} 行不是受支持的 flowchart 语法")
            parsed.nodes.forEach {
                if (!register(it)) return failure("流程图节点超过 $MAX_NODES 个安全上限")
            }
            if (edges.size + parsed.edges.size > MAX_EDGES) {
                return failure("流程图连线超过 $MAX_EDGES 条安全上限")
            }
            edges += parsed.edges
        }

        if (nodes.isEmpty()) return failure("尚未识别到流程图节点")
        return FlowchartParseResult.Success(layout(direction, nodes.values.toList(), edges))
    }

    private fun parseStatement(line: String): ParsedStatement? {
        var cursor = skipWhitespace(line, 0)
        val first = parseNode(line, cursor) ?: return null
        cursor = skipWhitespace(line, first.nextIndex)
        val statementNodes = ArrayList<ParsedNode>()
        val statementEdges = ArrayList<ParsedEdge>()
        statementNodes += first.node
        var previous = first.node.id

        if (cursor >= line.length) return ParsedStatement(statementNodes, statementEdges)

        while (cursor < line.length) {
            val connector = parseConnector(line, cursor) ?: return null
            cursor = skipWhitespace(line, connector.nextIndex)
            val next = parseNode(line, cursor) ?: return null
            statementNodes += next.node
            statementEdges += ParsedEdge(
                from = previous,
                to = next.node.id,
                label = connector.label,
                style = connector.style,
                directed = connector.directed,
            )
            previous = next.node.id
            cursor = skipWhitespace(line, next.nextIndex)
        }
        return ParsedStatement(statementNodes, statementEdges)
    }

    private fun parseNode(line: String, start: Int): ParsedNodeToken? {
        val idMatch = identifierPattern.find(line, start)?.takeIf { it.range.first == start } ?: return null
        val id = idMatch.value
        var cursor = idMatch.range.last + 1
        if (cursor >= line.length) {
            return ParsedNodeToken(ParsedNode(id, id, FlowchartNodeShape.Rectangle, explicit = false), cursor)
        }

        val delimiter = NODE_DELIMITERS.firstOrNull { line.startsWith(it.open, cursor) }
            ?: return ParsedNodeToken(ParsedNode(id, id, FlowchartNodeShape.Rectangle, explicit = false), cursor)
        val labelStart = cursor + delimiter.open.length
        val closeIndex = line.indexOf(delimiter.close, labelStart)
        if (closeIndex < 0) return null
        val rawLabel = line.substring(labelStart, closeIndex)
        val label = sanitizeLabel(rawLabel)
        if (label.length > MAX_LABEL_CHARS) return null
        cursor = closeIndex + delimiter.close.length
        return ParsedNodeToken(ParsedNode(id, label.ifBlank { id }, delimiter.shape, explicit = true), cursor)
    }

    private fun parseConnector(line: String, start: Int): ParsedConnector? {
        var cursor = skipWhitespace(line, start)
        val definition = CONNECTORS.firstOrNull { line.startsWith(it.token, cursor) } ?: return null
        cursor += definition.token.length
        cursor = skipWhitespace(line, cursor)
        var label = ""
        if (cursor < line.length && line[cursor] == '|') {
            val end = line.indexOf('|', cursor + 1)
            if (end < 0) return null
            label = sanitizeLabel(line.substring(cursor + 1, end))
            if (label.length > MAX_LABEL_CHARS) return null
            cursor = end + 1
        }
        return ParsedConnector(definition.style, definition.directed, label, cursor)
    }

    private fun sanitizeLabel(raw: String): String {
        var value = raw.trim()
        if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
            value = value.substring(1, value.length - 1)
        }
        value = htmlBreakPattern.replace(value, "\n")
        value = htmlTagPattern.replace(value, "")
        return value
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .trim()
    }

    private fun layout(
        direction: FlowchartDirection,
        parsedNodes: List<ParsedNode>,
        parsedEdges: List<ParsedEdge>,
    ): FlowchartDiagram {
        val ranks = assignRanks(parsedNodes, parsedEdges)
        val sizes = parsedNodes.associate { node -> node.id to estimateNodeSize(node) }
        val layers = parsedNodes.groupBy { ranks[it.id] ?: 0 }.toSortedMap()
        val padding = 36f
        val layerGap = 92f
        val nodeGap = 44f
        val horizontal = direction == FlowchartDirection.LeftRight || direction == FlowchartDirection.RightLeft
        val mutablePositions = LinkedHashMap<String, PositionedNode>()

        var diagramWidth: Float
        var diagramHeight: Float
        if (!horizontal) {
            val layerWidths = layers.mapValues { (_, layer) ->
                layer.sumOf { sizes.getValue(it.id).first.toDouble() }.toFloat() + nodeGap * (layer.size - 1).coerceAtLeast(0)
            }
            diagramWidth = (layerWidths.values.maxOrNull() ?: 120f) + padding * 2f
            var y = padding
            layers.forEach { (rank, layer) ->
                val layerHeight = layer.maxOf { sizes.getValue(it.id).second }
                var x = (diagramWidth - layerWidths.getValue(rank)) / 2f
                layer.forEach { node ->
                    val (width, height) = sizes.getValue(node.id)
                    mutablePositions[node.id] = PositionedNode(node, x, y + (layerHeight - height) / 2f, width, height)
                    x += width + nodeGap
                }
                y += layerHeight + layerGap
            }
            diagramHeight = y - layerGap + padding
        } else {
            val layerHeights = layers.mapValues { (_, layer) ->
                layer.sumOf { sizes.getValue(it.id).second.toDouble() }.toFloat() + nodeGap * (layer.size - 1).coerceAtLeast(0)
            }
            diagramHeight = (layerHeights.values.maxOrNull() ?: 80f) + padding * 2f
            var x = padding
            layers.forEach { (rank, layer) ->
                val layerWidth = layer.maxOf { sizes.getValue(it.id).first }
                var y = (diagramHeight - layerHeights.getValue(rank)) / 2f
                layer.forEach { node ->
                    val (width, height) = sizes.getValue(node.id)
                    mutablePositions[node.id] = PositionedNode(node, x + (layerWidth - width) / 2f, y, width, height)
                    y += height + nodeGap
                }
                x += layerWidth + layerGap
            }
            diagramWidth = x - layerGap + padding
        }

        if (direction == FlowchartDirection.BottomUp) {
            mutablePositions.keys.toList().forEach { id ->
                val node = mutablePositions.getValue(id)
                mutablePositions[id] = node.copy(top = diagramHeight - node.top - node.height)
            }
        } else if (direction == FlowchartDirection.RightLeft) {
            mutablePositions.keys.toList().forEach { id ->
                val node = mutablePositions.getValue(id)
                mutablePositions[id] = node.copy(left = diagramWidth - node.left - node.width)
            }
        }

        val nodes = mutablePositions.values.map { node ->
            FlowchartLayoutNode(
                id = node.parsed.id,
                label = node.parsed.label,
                shape = node.parsed.shape,
                left = node.left,
                top = node.top,
                width = node.width,
                height = node.height,
            )
        }
        val byId = nodes.associateBy(FlowchartLayoutNode::id)
        val edges = parsedEdges.mapNotNull { edge ->
            val from = byId[edge.from] ?: return@mapNotNull null
            val to = byId[edge.to] ?: return@mapNotNull null
            routeEdge(direction, from, to, edge)
        }
        return FlowchartDiagram(direction, nodes, edges, diagramWidth, diagramHeight)
    }

    private fun assignRanks(nodes: List<ParsedNode>, edges: List<ParsedEdge>): Map<String, Int> {
        val ids = nodes.map(ParsedNode::id)
        val indegree = ids.associateWith { 0 }.toMutableMap()
        val outgoing = ids.associateWith { mutableListOf<String>() }
        edges.forEach { edge ->
            if (edge.from != edge.to && edge.from in indegree && edge.to in indegree) {
                outgoing.getValue(edge.from) += edge.to
                indegree[edge.to] = indegree.getValue(edge.to) + 1
            }
        }
        val queue = ArrayDeque(ids.filter { indegree.getValue(it) == 0 })
        val ranks = ids.associateWith { 0 }.toMutableMap()
        val processed = HashSet<String>()
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (!processed.add(id)) continue
            outgoing.getValue(id).forEach { target ->
                ranks[target] = max(ranks.getValue(target), ranks.getValue(id) + 1)
                indegree[target] = indegree.getValue(target) - 1
                if (indegree.getValue(target) == 0) queue.addLast(target)
            }
        }
        val unresolved = ids.filterNot(processed::contains)
        if (unresolved.isNotEmpty()) {
            val cycleRank = (processed.maxOfOrNull { ranks.getValue(it) } ?: -1) + 1
            unresolved.forEach { ranks[it] = cycleRank }
        }
        return ranks
    }

    private fun estimateNodeSize(node: ParsedNode): Pair<Float, Float> {
        val explicitLines = node.label.count { it == '\n' } + 1
        val visualUnits = node.label.lineSequence().maxOfOrNull { line ->
            line.sumOf { char -> if (char.code >= 0x2E80) 10 else 6 }
        } ?: 12
        val wrappedLines = max(explicitLines, ceil(visualUnits / 132f).toInt())
        var width = (visualUnits + 40).coerceIn(120, 252).toFloat()
        var height = (44 + wrappedLines * 22).coerceIn(66, 154).toFloat()
        if (node.shape == FlowchartNodeShape.Diamond) {
            width = max(width, 154f)
            height = max(height, 92f)
        }
        if (node.shape == FlowchartNodeShape.Circle) {
            val side = max(width, height).coerceIn(96f, 180f)
            width = side
            height = side
        }
        return width to height
    }

    private fun routeEdge(
        direction: FlowchartDirection,
        from: FlowchartLayoutNode,
        to: FlowchartLayoutNode,
        edge: ParsedEdge,
    ): FlowchartLayoutEdge {
        val points = if (from.id == to.id) {
            listOf(
                FlowchartPoint(from.right, from.centerY),
                FlowchartPoint(from.right + 34f, from.centerY),
                FlowchartPoint(from.right + 34f, from.top - 28f),
                FlowchartPoint(from.centerX, from.top - 28f),
                FlowchartPoint(from.centerX, from.top),
            )
        } else when (direction) {
            FlowchartDirection.TopDown, FlowchartDirection.BottomUp -> {
                if (kotlin.math.abs(from.centerY - to.centerY) < 1f) {
                    val forward = from.centerX <= to.centerX
                    listOf(
                        FlowchartPoint(if (forward) from.right else from.left, from.centerY),
                        FlowchartPoint(if (forward) to.left else to.right, to.centerY),
                    )
                } else {
                    val down = direction == FlowchartDirection.TopDown
                    val start = FlowchartPoint(from.centerX, if (down) from.bottom else from.top)
                    val end = FlowchartPoint(to.centerX, if (down) to.top else to.bottom)
                    val middle = (start.y + end.y) / 2f
                    listOf(start, FlowchartPoint(start.x, middle), FlowchartPoint(end.x, middle), end)
                }
            }
            FlowchartDirection.LeftRight, FlowchartDirection.RightLeft -> {
                if (kotlin.math.abs(from.centerX - to.centerX) < 1f) {
                    val down = from.centerY <= to.centerY
                    listOf(
                        FlowchartPoint(from.centerX, if (down) from.bottom else from.top),
                        FlowchartPoint(to.centerX, if (down) to.top else to.bottom),
                    )
                } else {
                    val right = direction == FlowchartDirection.LeftRight
                    val start = FlowchartPoint(if (right) from.right else from.left, from.centerY)
                    val end = FlowchartPoint(if (right) to.left else to.right, to.centerY)
                    val middle = (start.x + end.x) / 2f
                    listOf(start, FlowchartPoint(middle, start.y), FlowchartPoint(middle, end.y), end)
                }
            }
        }
        val centerSegment = (points.size - 2).coerceAtLeast(0)
        val first = points[centerSegment]
        val second = points[(centerSegment + 1).coerceAtMost(points.lastIndex)]
        val labelPosition = FlowchartPoint((first.x + second.x) / 2f, (first.y + second.y) / 2f)
        return FlowchartLayoutEdge(edge.from, edge.to, edge.label, edge.style, edge.directed, points, labelPosition)
    }

    private fun parseDirection(value: String): FlowchartDirection = when (value.uppercase()) {
        "BT" -> FlowchartDirection.BottomUp
        "LR" -> FlowchartDirection.LeftRight
        "RL" -> FlowchartDirection.RightLeft
        else -> FlowchartDirection.TopDown
    }

    private fun skipWhitespace(value: String, from: Int): Int {
        var index = from
        while (index < value.length && value[index].isWhitespace()) index++
        return index
    }

    private fun failure(message: String) = FlowchartParseResult.Failure(message)

    private data class ParsedNode(
        val id: String,
        val label: String,
        val shape: FlowchartNodeShape,
        val explicit: Boolean,
    )
    private data class ParsedEdge(
        val from: String,
        val to: String,
        val label: String,
        val style: FlowchartEdgeStyle,
        val directed: Boolean,
    )
    private data class ParsedStatement(val nodes: List<ParsedNode>, val edges: List<ParsedEdge>)
    private data class ParsedNodeToken(val node: ParsedNode, val nextIndex: Int)
    private data class ParsedConnector(
        val style: FlowchartEdgeStyle,
        val directed: Boolean,
        val label: String,
        val nextIndex: Int,
    )
    private data class PositionedNode(
        val parsed: ParsedNode,
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
    )
    private data class NodeDelimiter(val open: String, val close: String, val shape: FlowchartNodeShape)
    private data class ConnectorDefinition(val token: String, val style: FlowchartEdgeStyle, val directed: Boolean)

    private val NODE_DELIMITERS = listOf(
        NodeDelimiter("([", "])", FlowchartNodeShape.Ellipse),
        NodeDelimiter("((", "))", FlowchartNodeShape.Circle),
        NodeDelimiter("[[", "]]", FlowchartNodeShape.Rectangle),
        NodeDelimiter("[", "]", FlowchartNodeShape.Rectangle),
        NodeDelimiter("{", "}", FlowchartNodeShape.Diamond),
        NodeDelimiter("(", ")", FlowchartNodeShape.Rounded),
        NodeDelimiter(">", "]", FlowchartNodeShape.Rounded),
    )
    private val CONNECTORS = listOf(
        ConnectorDefinition("-.->", FlowchartEdgeStyle.Dashed, directed = true),
        ConnectorDefinition("==>", FlowchartEdgeStyle.Thick, directed = true),
        ConnectorDefinition("-->", FlowchartEdgeStyle.Solid, directed = true),
        ConnectorDefinition("-.-", FlowchartEdgeStyle.Dashed, directed = false),
        ConnectorDefinition("===", FlowchartEdgeStyle.Thick, directed = false),
        ConnectorDefinition("---", FlowchartEdgeStyle.Solid, directed = false),
    )
}

@Composable
internal fun FlowchartMarkdown(
    result: FlowchartParseResult,
    source: String,
    activeTail: Boolean,
    modifier: Modifier = Modifier,
    contentColor: Color = Color.Unspecified,
) {
    var lastSuccessful by remember { mutableStateOf<FlowchartParseResult.Success?>(null) }
    val currentSuccess = result as? FlowchartParseResult.Success
    LaunchedEffect(currentSuccess) {
        if (currentSuccess != null) lastSuccessful = currentSuccess
    }
    val visibleSuccess = currentSuccess ?: if (activeTail) lastSuccessful else null
    if (visibleSuccess != null) {
        FlowchartDiagramCard(
            diagram = visibleSuccess.diagram,
            modifier = modifier,
            contentColor = contentColor,
            updating = activeTail && currentSuccess == null,
        )
    } else {
        FlowchartFailureCard(
            result = result as FlowchartParseResult.Failure,
            source = source,
            activeTail = activeTail,
            modifier = modifier,
        )
    }
}

@Composable
private fun FlowchartDiagramCard(
    diagram: FlowchartDiagram,
    modifier: Modifier,
    contentColor: Color,
    updating: Boolean,
) {
    val textColor = if (contentColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else contentColor
    val nodeFill = MaterialTheme.colorScheme.secondaryContainer
    val nodeStroke = MaterialTheme.colorScheme.outline
    val edgeColor = MaterialTheme.colorScheme.primary
    val edgeLabelFill = MaterialTheme.colorScheme.surfaceContainerHighest
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 192)
    val nodeTextStyle = MaterialTheme.typography.labelLarge.copy(
        color = textColor,
        textAlign = TextAlign.Center,
        fontWeight = FontWeight.Medium,
        fontSize = with(density) { 16f.toSp() },
    )
    val edgeTextStyle = MaterialTheme.typography.labelSmall.copy(
        color = textColor,
        fontSize = with(density) { 12f.toSp() },
    )
    val nodeLayouts = remember(diagram, nodeTextStyle) {
        diagram.nodes.associate { node ->
            node.id to textMeasurer.measure(
                text = AnnotatedString(node.label),
                style = nodeTextStyle,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
                maxLines = 5,
                constraints = Constraints(maxWidth = (node.width - 28f).coerceAtLeast(24f).toInt()),
            )
        }
    }
    val edgeLayouts = remember(diagram, edgeTextStyle) {
        diagram.edges.filter { it.label.isNotBlank() }.associate { edge ->
            edge to textMeasurer.measure(AnnotatedString(edge.label), style = edgeTextStyle, maxLines = 2)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text("流程图", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (updating) {
                    LoadingIndicator(Modifier.size(14.dp))
                    Text(
                        "更新中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val availableWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val minHeightPx = with(density) { 160.dp.toPx() }
                val maxHeightPx = with(density) { 520.dp.toPx() }
                val desiredHeightPx = (availableWidthPx * diagram.height / diagram.width.coerceAtLeast(1f))
                    .coerceIn(minHeightPx, maxHeightPx)
                val canvasHeight = with(density) { desiredHeightPx.toDp() }
                val inset = with(density) { 8.dp.toPx() }
                val scale = minOf(
                    (availableWidthPx - inset * 2f) / diagram.width.coerceAtLeast(1f),
                    (desiredHeightPx - inset * 2f) / diagram.height.coerceAtLeast(1f),
                ).coerceAtLeast(.02f)
                val offsetX = (availableWidthPx - diagram.width * scale) / 2f
                val offsetY = (desiredHeightPx - diagram.height * scale) / 2f

                Canvas(Modifier.fillMaxWidth().height(canvasHeight)) {
                    withTransform({
                        translate(offsetX, offsetY)
                        scale(scale, scale, pivot = Offset.Zero)
                    }) {
                        diagram.edges.forEach { edge ->
                            drawFlowchartEdge(edge, edgeColor, edgeLabelFill, edgeLayouts[edge])
                        }
                        diagram.nodes.forEach { node ->
                            drawFlowchartNode(node, nodeFill, nodeStroke)
                            nodeLayouts[node.id]?.let { layout ->
                                drawText(
                                    textLayoutResult = layout,
                                    topLeft = Offset(
                                        node.left + (node.width - layout.size.width) / 2f,
                                        node.top + (node.height - layout.size.height) / 2f,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlowchartNode(
    node: FlowchartLayoutNode,
    fill: Color,
    strokeColor: Color,
) {
    val topLeft = Offset(node.left, node.top)
    val size = Size(node.width, node.height)
    val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (node.shape) {
        FlowchartNodeShape.Rectangle -> {
            drawRect(fill, topLeft, size)
            drawRect(strokeColor, topLeft, size, style = stroke)
        }
        FlowchartNodeShape.Rounded -> {
            val radius = CornerRadius(18f, 18f)
            drawRoundRect(fill, topLeft, size, radius)
            drawRoundRect(strokeColor, topLeft, size, radius, style = stroke)
        }
        FlowchartNodeShape.Ellipse, FlowchartNodeShape.Circle -> {
            drawOval(fill, topLeft, size)
            drawOval(strokeColor, topLeft, size, style = stroke)
        }
        FlowchartNodeShape.Diamond -> {
            val path = Path().apply {
                moveTo(node.centerX, node.top)
                lineTo(node.right, node.centerY)
                lineTo(node.centerX, node.bottom)
                lineTo(node.left, node.centerY)
                close()
            }
            drawPath(path, fill)
            drawPath(path, strokeColor, style = stroke)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlowchartEdge(
    edge: FlowchartLayoutEdge,
    color: Color,
    labelFill: Color,
    labelLayout: androidx.compose.ui.text.TextLayoutResult?,
) {
    if (edge.points.size < 2) return
    val width = if (edge.style == FlowchartEdgeStyle.Thick) 3.8f else 2.2f
    val pathEffect = if (edge.style == FlowchartEdgeStyle.Dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null
    val stroke = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect)
    val path = Path().apply {
        moveTo(edge.points.first().x, edge.points.first().y)
        edge.points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, color, style = stroke)
    if (edge.directed) {
        val end = edge.points.last()
        val previous = edge.points.asReversed().drop(1).firstOrNull { it.x != end.x || it.y != end.y }
        if (previous != null) {
            val angle = atan2(end.y - previous.y, end.x - previous.x)
            val spread = (PI / 7.0).toFloat()
            val length = 12f
            val first = Offset(end.x - cos(angle - spread) * length, end.y - sin(angle - spread) * length)
            val second = Offset(end.x - cos(angle + spread) * length, end.y - sin(angle + spread) * length)
            drawLine(color, Offset(end.x, end.y), first, width, StrokeCap.Round)
            drawLine(color, Offset(end.x, end.y), second, width, StrokeCap.Round)
        }
    }
    labelLayout?.let { layout ->
        val padX = 6f
        val padY = 3f
        val left = edge.labelPosition.x - layout.size.width / 2f
        val top = edge.labelPosition.y - layout.size.height / 2f
        drawRoundRect(
            labelFill,
            Offset(left - padX, top - padY),
            Size(layout.size.width + padX * 2f, layout.size.height + padY * 2f),
            CornerRadius(8f, 8f),
        )
        drawText(layout, topLeft = Offset(left, top))
    }
}

@Composable
private fun FlowchartFailureCard(
    result: FlowchartParseResult.Failure,
    source: String,
    activeTail: Boolean,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (activeTail) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.errorContainer,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeTail) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LoadingIndicator(Modifier.size(20.dp))
                    Text("正在生成流程图", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Text(
                    "流程图无法渲染：${result.message}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    source,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    style = TextStyle(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
