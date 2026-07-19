@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.feng.suixinji.ui.editor

import android.graphics.BitmapFactory
import android.util.Log
import android.view.MotionEvent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.ink.authoring.compose.InProgressStrokes
import com.feng.suixinji.ink.DeviceInkRecognizer
import com.feng.suixinji.ink.InkSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URL
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.math.roundToInt

/**
 * 笔迹美化算法：高斯滤波去抖 + Catmull-Rom 样条平滑
 * 保留用户手写笔迹整体形状，仅去除高频抖动并生成平滑贝塞尔曲线。
 */
object StrokeSmoother {
    /**
     * 对原始采样点做高斯滤波去抖。
     * @param sigma 标准差，1.0~1.8 适合手写去抖
     */
    fun gaussianSmooth(points: List<Offset>, sigma: Float = 1.3f): List<Offset> {
        if (points.size <= 2 || sigma <= 0f) return points
        val maxRadius = (3 * sigma).toInt().coerceAtLeast(1)
        val n = points.size
        return List(n) { i ->
            // 端点采用对称截断窗口(而非边缘复制),首尾采样点保持原位,
            // 避免起笔/收笔被平滑拉向笔画内部、与真实落笔位置不符。
            val radius = minOf(maxRadius, i, n - 1 - i)
            if (radius == 0) return@List points[i]
            var sx = 0f; var sy = 0f; var sw = 0f
            for (j in -radius..radius) {
                val w = exp(-(j * j) / (2f * sigma * sigma))
                sx += points[i + j].x * w
                sy += points[i + j].y * w
                sw += w
            }
            Offset(sx / sw, sy / sw)
        }
    }

    /** 与 [gaussianSmooth] 相同的端点截断窗口,用于压感等标量序列的平滑。 */
    fun smoothScalars(values: List<Float>, sigma: Float = 1.3f): List<Float> {
        if (values.size <= 2 || sigma <= 0f) return values
        val maxRadius = (3 * sigma).toInt().coerceAtLeast(1)
        val n = values.size
        return List(n) { i ->
            val radius = minOf(maxRadius, i, n - 1 - i)
            if (radius == 0) return@List values[i]
            var sv = 0f; var sw = 0f
            for (j in -radius..radius) {
                val w = exp(-(j * j) / (2f * sigma * sigma))
                sv += values[i + j] * w
                sw += w
            }
            sv / sw
        }
    }

    /**
     * Catmull-Rom 样条转三次贝塞尔，生成平滑 Path。
     * 曲线经过所有控制点，最大程度保留用户运笔风格。
     * @param tension 张力，0.3~0.5 适合手写
     */
    fun catmullRomToPath(points: List<Offset>, tension: Float = 0.4f): Path {
        val path = Path()
        if (points.isEmpty()) return path
        if (points.size == 1) { path.moveTo(points[0].x, points[0].y); return path }
        // 端点镜像补齐
        val p = ArrayList<Offset>(points.size + 2)
        p.add(Offset(2 * points[0].x - points[1].x, 2 * points[0].y - points[1].y))
        p.addAll(points)
        p.add(Offset(2 * points.last().x - points[points.size - 2].x, 2 * points.last().y - points[points.size - 2].y))
        path.moveTo(points[0].x, points[0].y)
        val k = tension / 3f
        for (i in 0 until points.size - 1) {
            val p0 = p[i]; val p1 = p[i + 1]; val p2 = p[i + 2]; val p3 = p[i + 3]
            val c1 = Offset(p1.x + (p2.x - p0.x) * k, p1.y + (p2.y - p0.y) * k)
            val c2 = Offset(p2.x - (p3.x - p1.x) * k, p2.y - (p3.y - p1.y) * k)
            path.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
        }
        return path
    }

    /**
     * 一站式美化：高斯去抖 + Catmull-Rom 平滑，输出 Path。
     */
    fun beautify(points: List<Offset>, sigma: Float = 1.3f, tension: Float = 0.4f): Path {
        if (points.size < 2) {
            val path = Path()
            points.firstOrNull()?.let { path.moveTo(it.x, it.y) }
            return path
        }
        val denoised = gaussianSmooth(points, sigma)
        return catmullRomToPath(denoised, tension)
    }
}

/** 荧光笔的旧版画刷标记:渲染时保持恒定宽度,不做压感变宽。 */
const val LEGACY_HIGHLIGHTER_BRUSH_ID = "legacy_highlighter"

/**
 * 美化并绘制一条笔迹:高斯去抖 + Catmull-Rom 平滑。
 * [pressureSensitive] 时按平滑后的 USI 压感逐段调制线宽(0.5 压感为标称宽度);
 * 压感几乎恒定(如手指输入)时退回单路径恒宽绘制。
 * 透明度小于 1 的变宽笔迹通过 saveLayer 整体施加透明度,避免分段重叠处变深。
 */
private fun DrawScope.drawBeautifiedStroke(
    points: List<UPoint>,
    toScreen: (UPoint) -> Offset,
    color: Color,
    baseWidthPx: Float,
    opacity: Float,
    pressureSensitive: Boolean,
    tension: Float = 0.4f
) {
    if (points.size < 2) return
    val smoothed = StrokeSmoother.gaussianSmooth(points.map(toScreen))
    val pressures = if (pressureSensitive) {
        StrokeSmoother.smoothScalars(points.map { it.pressure.coerceIn(0f, 1f) })
    } else null
    if (pressures == null || pressures.max() - pressures.min() <= .02f) {
        val path = StrokeSmoother.catmullRomToPath(smoothed, tension)
        drawPath(path, color.copy(alpha = opacity), style = Stroke(baseWidthPx, cap = StrokeCap.Round))
        return
    }
    val widths = FloatArray(smoothed.size) { i ->
        baseWidthPx * (.5f + pressures[i]).coerceIn(.5f, 1.5f)
    }
    val needsLayer = opacity < .999f
    if (needsLayer) {
        var left = Float.POSITIVE_INFINITY; var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY; var bottom = Float.NEGATIVE_INFINITY
        smoothed.forEach {
            left = min(left, it.x); top = min(top, it.y)
            right = max(right, it.x); bottom = max(bottom, it.y)
        }
        val pad = widths.max() / 2f + 2f
        drawContext.canvas.saveLayer(
            Rect(left - pad, top - pad, right + pad, bottom + pad),
            Paint().apply { alpha = opacity }
        )
    }
    try {
        // 与 catmullRomToPath 相同的端点镜像补齐,逐段生成三次贝塞尔并施加两端平均宽度。
        val p = ArrayList<Offset>(smoothed.size + 2)
        p.add(Offset(2 * smoothed[0].x - smoothed[1].x, 2 * smoothed[0].y - smoothed[1].y))
        p.addAll(smoothed)
        p.add(Offset(
            2 * smoothed.last().x - smoothed[smoothed.size - 2].x,
            2 * smoothed.last().y - smoothed[smoothed.size - 2].y
        ))
        val k = tension / 3f
        val segmentColor = if (needsLayer) color.copy(alpha = 1f) else color.copy(alpha = opacity)
        val segment = Path()
        for (i in 0 until smoothed.size - 1) {
            val p0 = p[i]; val p1 = p[i + 1]; val p2 = p[i + 2]; val p3 = p[i + 3]
            val c1 = Offset(p1.x + (p2.x - p0.x) * k, p1.y + (p2.y - p0.y) * k)
            val c2 = Offset(p2.x - (p3.x - p1.x) * k, p2.y - (p3.y - p1.y) * k)
            segment.rewind()
            segment.moveTo(p1.x, p1.y)
            segment.cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
            drawPath(
                segment, segmentColor,
                style = Stroke((widths[i] + widths[i + 1]) / 2f, cap = StrokeCap.Round)
            )
        }
    } finally {
        if (needsLayer) drawContext.canvas.restore()
    }
}

private fun shapePathEffect(lineStyle: String, width: Float): PathEffect? = when (lineStyle) {
    "dashed" -> PathEffect.dashPathEffect(
        floatArrayOf(max(12f, width * 4f), max(8f, width * 2.4f))
    )
    "dotted" -> PathEffect.dashPathEffect(
        floatArrayOf(max(.2f, width * .04f), max(7f, width * 2.35f))
    )
    else -> null
}

private fun DrawScope.drawStyledLine(
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
    lineStyle: String
) {
    if (lineStyle == "dotted") {
        val radius = width.coerceAtLeast(1f) / 2f
        LineStyleGeometry.dottedCenters(start.x, start.y, end.x, end.y, width).forEach { point ->
            drawCircle(color = color, radius = radius, center = Offset(point.x, point.y))
        }
        return
    }
    if (lineStyle != "wavy") {
        val path = Path().apply { moveTo(start.x, start.y); lineTo(end.x, end.y) }
        drawPath(
            path,
            color,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = shapePathEffect(lineStyle, width)
            )
        )
        return
    }
    val points = LineStyleGeometry.wavyPoints(start.x, start.y, end.x, end.y, width)
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { point -> lineTo(point.x, point.y) }
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
}

private fun DrawScope.drawStyledRect(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    if (lineStyle == "wavy") {
        val topRight = topLeft + Offset(size.width, 0f)
        val bottomLeft = topLeft + Offset(0f, size.height)
        val bottomRight = topLeft + Offset(size.width, size.height)
        drawStyledLine(topLeft, topRight, color, width, lineStyle)
        drawStyledLine(topRight, bottomRight, color, width, lineStyle)
        drawStyledLine(bottomRight, bottomLeft, color, width, lineStyle)
        drawStyledLine(bottomLeft, topLeft, color, width, lineStyle)
    } else {
        drawRect(
            color,
            topLeft,
            size,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = shapePathEffect(lineStyle, width)
            )
        )
    }
}

private fun DrawScope.drawStyledOval(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    if (lineStyle != "wavy") {
        drawOval(
            color,
            topLeft,
            size,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                pathEffect = shapePathEffect(lineStyle, width)
            )
        )
        return
    }
    val center = topLeft + Offset(size.width / 2f, size.height / 2f)
    val radiusX = size.width / 2f
    val radiusY = size.height / 2f
    val amplitude = max(2.5f, width)
    val steps = 128
    val path = Path()
    for (index in 0..steps) {
        val angle = 2f * Math.PI.toFloat() * index / steps
        val wave = kotlin.math.sin(angle * 12f) * amplitude
        val x = center.x + (radiusX + wave).coerceAtLeast(1f) * kotlin.math.cos(angle)
        val y = center.y + (radiusY + wave).coerceAtLeast(1f) * kotlin.math.sin(angle)
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
}

private fun DrawScope.drawArrowPreview(
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
    lineStyle: String = "solid"
) {
    drawStyledLine(start, end, color, width, lineStyle)
    val head = LineStyleGeometry.arrowHead(start.x, start.y, end.x, end.y, width) ?: return
    // 箭头尖端保持一笔清晰实线；若把 dotted/wavy 再应用到两条短边，尖端会变成散点或弯钩。
    drawStyledLine(end, Offset(head.first.x, head.first.y), color, width, "solid")
    drawStyledLine(end, Offset(head.second.x, head.second.y), color, width, "solid")
}

private fun DrawScope.drawShapePrimitive(
    shape: String,
    topLeft: Offset,
    size: Size,
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
    lineStyle: String
) {
    when (shape) {
        "ellipse" -> drawStyledOval(topLeft, size, color, width, lineStyle)
        "triangle" -> {
            val top = topLeft + Offset(size.width / 2f, 0f)
            val bottomLeft = topLeft + Offset(0f, size.height)
            val bottomRight = topLeft + Offset(size.width, size.height)
            drawStyledLine(top, bottomRight, color, width, lineStyle)
            drawStyledLine(bottomRight, bottomLeft, color, width, lineStyle)
            drawStyledLine(bottomLeft, top, color, width, lineStyle)
        }
        "diamond" -> {
            val top = topLeft + Offset(size.width / 2f, 0f)
            val right = topLeft + Offset(size.width, size.height / 2f)
            val bottom = topLeft + Offset(size.width / 2f, size.height)
            val left = topLeft + Offset(0f, size.height / 2f)
            drawStyledLine(top, right, color, width, lineStyle)
            drawStyledLine(right, bottom, color, width, lineStyle)
            drawStyledLine(bottom, left, color, width, lineStyle)
            drawStyledLine(left, top, color, width, lineStyle)
        }
        "line" -> drawStyledLine(start, end, color, width, lineStyle)
        "arrow" -> drawArrowPreview(start, end, color, width, lineStyle)
        else -> drawStyledRect(topLeft, size, color, width, lineStyle)
    }
}

private fun DrawScope.drawCuboid(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    val depth = max(8f, min(size.width, size.height) * .18f)
        .coerceAtMost(min(size.width, size.height) * .42f)
    val faceSize = Size((size.width - depth).coerceAtLeast(1f), (size.height - depth).coerceAtLeast(1f))
    val backTopLeft = topLeft + Offset(depth, 0f)
    val frontTopLeft = topLeft + Offset(0f, depth)
    drawStyledRect(backTopLeft, faceSize, color.copy(alpha = color.alpha * .68f), width, lineStyle)
    drawStyledRect(frontTopLeft, faceSize, color, width, lineStyle)
    listOf(
        frontTopLeft to backTopLeft,
        frontTopLeft + Offset(faceSize.width, 0f) to backTopLeft + Offset(faceSize.width, 0f),
        frontTopLeft + Offset(0f, faceSize.height) to backTopLeft + Offset(0f, faceSize.height),
        frontTopLeft + Offset(faceSize.width, faceSize.height) to backTopLeft + Offset(faceSize.width, faceSize.height)
    ).forEach { (front, back) -> drawStyledLine(front, back, color, width, lineStyle) }
}

private fun DrawScope.drawSphere(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    drawStyledOval(topLeft, size, color, width, lineStyle)
    drawStyledOval(
        topLeft + Offset(size.width * .3f, 0f),
        Size(size.width * .4f, size.height),
        color.copy(alpha = color.alpha * .72f), width, lineStyle
    )
    drawStyledOval(
        topLeft + Offset(0f, size.height * .33f),
        Size(size.width, size.height * .34f),
        color.copy(alpha = color.alpha * .72f), width, lineStyle
    )
}

private fun DrawScope.drawCylinder(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    val capHeight = (size.height * .24f).coerceAtMost(size.width * .34f).coerceAtLeast(1f)
    val bottomTop = topLeft + Offset(0f, size.height - capHeight)
    drawStyledOval(topLeft, Size(size.width, capHeight), color, width, lineStyle)
    drawStyledOval(bottomTop, Size(size.width, capHeight), color, width, lineStyle)
    val topCenterY = topLeft.y + capHeight / 2f
    val bottomCenterY = bottomTop.y + capHeight / 2f
    drawStyledLine(Offset(topLeft.x, topCenterY), Offset(topLeft.x, bottomCenterY), color, width, lineStyle)
    drawStyledLine(
        Offset(topLeft.x + size.width, topCenterY),
        Offset(topLeft.x + size.width, bottomCenterY),
        color, width, lineStyle
    )
}

private fun DrawScope.drawCone(
    topLeft: Offset,
    size: Size,
    color: Color,
    width: Float,
    lineStyle: String
) {
    val capHeight = (size.height * .24f).coerceAtMost(size.width * .34f).coerceAtLeast(1f)
    val baseTop = topLeft.y + size.height - capHeight
    val apex = topLeft + Offset(size.width / 2f, 0f)
    val baseCenterY = baseTop + capHeight / 2f
    drawStyledOval(Offset(topLeft.x, baseTop), Size(size.width, capHeight), color, width, lineStyle)
    drawStyledLine(apex, Offset(topLeft.x, baseCenterY), color, width, lineStyle)
    drawStyledLine(apex, Offset(topLeft.x + size.width, baseCenterY), color, width, lineStyle)
}

internal fun DrawScope.drawDimensionalShape(
    shape: String,
    topLeft: Offset,
    size: Size,
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
    lineStyle: String,
    dimension: String
) {
    val resolvedShape = if (dimension == "3d" && shape !in setOf("cuboid", "sphere", "cylinder", "cone")) {
        "cuboid"
    } else shape
    when (resolvedShape) {
        "cuboid" -> drawCuboid(topLeft, size, color, width, lineStyle)
        "sphere" -> drawSphere(topLeft, size, color, width, lineStyle)
        "cylinder" -> drawCylinder(topLeft, size, color, width, lineStyle)
        "cone" -> drawCone(topLeft, size, color, width, lineStyle)
        else -> drawShapePrimitive(resolvedShape, topLeft, size, start, end, color, width, lineStyle)
    }
}

enum class GesturePhase { Idle, DrawingLasso, SelectionActive, Transforming, DrawingElement }

data class UnifiedSelection(
    val pageId: String? = null,
    val elementIds: Set<String> = emptySet(),
    val lasso: List<UPoint> = emptyList(),
    val phase: GesturePhase = GesturePhase.Idle
) {
    val active get() = elementIds.isNotEmpty()
}

private const val INK_RECOGNITION_IDLE_MS = 1200L

private data class PendingInkRecognition(
    val elementId: String,
    val samples: List<InkSample>
)

@Composable
fun UnifiedPageCanvas(
    page: PageV2,
    tool: EditorTool,
    selectionKinds: Set<ElementKind>,
    selectLocked: Boolean,
    fullyEnclosed: Boolean,
    rectangularLasso: Boolean,
    selection: UnifiedSelection,
    penColor: Long,
    penWidth: Float,
    penOpacity: Float,
    eraserSize: Float,
    textStyle: RichStyle,
    shapeType: String,
    shapeLineStyle: String,
    shapeDimension: String,
    tableRows: Int,
    tableColumns: Int,
    tableHeaderRow: Boolean,
    tableHeaderColumn: Boolean,
    tableColor: Long,
    stickyStyle: String,
    stickyColor: Long,
    sticker: String,
    stickerStyle: String,
    stickerColor: Long,
    onSelectionChanged: (UnifiedSelection) -> Unit,
    onElementsChanged: (List<CanvasElement>) -> Unit,
    onRequestImage: (UPoint) -> Unit,
    onEditFormula: (FormulaElement) -> Unit = {},
    onEditPlot: (PlotElement) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activePath by remember { mutableStateOf<List<UPoint>>(emptyList()) }
    var gestureLasso by remember { mutableStateOf<List<UPoint>>(emptyList()) }
    var gestureStart by remember { mutableStateOf<UPoint?>(null) }
    var lastPoint by remember { mutableStateOf<UPoint?>(null) }
    var movingSelection by remember { mutableStateOf(false) }
    var stickerTransformPreview by remember(page.id) { mutableStateOf<CanvasElement?>(null) }
    var croppingStickerId by remember(page.id) { mutableStateOf<String?>(null) }
    var cropDraft by remember(page.id) { mutableStateOf(NormalizedCropRect.Full) }
    var laserPath by remember { mutableStateOf<List<UPoint>>(emptyList()) }
    var pinchDistance by remember { mutableFloatStateOf(0f) }
    var penElementsSnapshot by remember(page.id) { mutableStateOf(page.elements) }
    LaunchedEffect(page.elements) {
        penElementsSnapshot = page.elements
    }
    val recognitionScope = rememberCoroutineScope()

    var pendingInkRecognition by remember(page.id) {
        mutableStateOf<List<PendingInkRecognition>>(emptyList())
    }

    var inkDebounceJob by remember(page.id) {
        mutableStateOf<Job?>(null)
    }

    val inkRecognitionMutex = remember(page.id) {
        Mutex()
    }

    DisposableEffect(page.id) {
        onDispose {
            inkDebounceJob?.cancel()
        }
    }

    val density = LocalDensity.current
    val selectionColor = MaterialTheme.colorScheme.primary
    val tablePreviewColor = Color(tableColor)
    val sx = if (canvasSize.width > 0) canvasSize.width / page.width else 1f
    val sy = if (canvasSize.height > 0) canvasSize.height / page.height else sx
    val scale = min(sx, sy)
    // 单选的可变换元素：贴纸 / 文本块 / 表格共用同一套移动-缩放-旋转-删除覆盖层
    val selectedStickerSource: CanvasElement? = if (selection.pageId == page.id && selection.elementIds.size == 1) {
        page.elements.singleOrNull { it.id in selection.elementIds }?.takeIf {
            it is StickerElement || it is TextElement || it is TableElement || it is FormulaElement
        }
    } else null
    val selectedSticker = stickerTransformPreview
        ?.takeIf { it.id == selectedStickerSource?.id }
        ?: selectedStickerSource
    val displayedSelectedSticker = selectedSticker?.let { transformElement ->
        if (transformElement is StickerElement && croppingStickerId == transformElement.id) {
            // StickerElement.frame 保存的是“裁切后的可见框”。进入裁切时先按旧 crop
            // 反推出完整原图框，否则二次裁切会把完整原图挤进小框，裁切窗与图像坐标
            // 不再一致。完整框也必须围绕旋转后的旧裁切中心反推，避免旋转贴纸跳位。
            transformElement.copy(
                crop = NormalizedCropRect.Full,
                frame = fullStickerFrame(transformElement.frame, transformElement.crop, transformElement.rotation)
            )
        } else transformElement
    }
    LaunchedEffect(selectedStickerSource?.id) {
        if (stickerTransformPreview?.id != selectedStickerSource?.id) stickerTransformPreview = null
        if (croppingStickerId != selectedStickerSource?.id) {
            croppingStickerId = null
            cropDraft = NormalizedCropRect.Full
        }
    }
    // 已完成笔迹的 Stroke 对象缓存。onStrokesFinished 时直接放入内存中的
    // Stroke，只有从磁盘恢复的旧笔迹才需要 Base64 解码 + 重建网格。
    // 否则每写一笔都会对整页笔迹全量重建，拖长湿墨→干墨交接的那一帧，
    // 表现为"写一笔闪一次"。
    val strokeCache = remember(page.id) { mutableMapOf<String, androidx.ink.strokes.Stroke>() }
    val pressureStrokes = remember(page.elements) {
        page.elements.filterIsInstance<InkElement>()
            .filter { it.brushId == PRESSURE_PEN_BRUSH_ID && it.encodedInputs.isNotBlank() }
            .mapNotNull { element ->
                val stroke = strokeCache[element.id] ?: PressurePenEngine.restore(
                    element.encodedInputs, element.color, element.strokeWidth,
                    element.opacity, element.brushEpsilon
                )?.also { strokeCache[element.id] = it }
                stroke?.let { element.id to it }
            }
            .toMap()
    }
    val pressureBrush = remember(penColor, penWidth, penOpacity) {
        PressurePenEngine.createBrush(penColor, penWidth, penOpacity)
    }
    // InProgressStrokes 内部的 pointerInput 协程不会因画刷参数变化而重启，
    // 直接依赖 defaultBrush 会让笔色固化在首次组合时的值（默认黑色）。
    // 通过 State 在每次起笔时读取最新的颜色/粗细/透明度。
    val currentPressureBrush = rememberUpdatedState(pressureBrush)
    var hoverPoint by remember { mutableStateOf<Offset?>(null) }
    // 刚完成、尚未写入文档状态的钢笔笔迹。湿墨被移除的同一帧由画布用
    // 同一个 Stroke 对象原位补画（仅触发 draw 级失效），重量级的文档提交
    // 推迟到下一帧执行——两帧渲染像素级一致，交接完全无感。
    var freshStrokes by remember(page.id) {
        mutableStateOf<List<Pair<InkElement, androidx.ink.strokes.Stroke>>>(emptyList())
    }
    LaunchedEffect(page.elements) {
        // 文档提交落地后清理补画条目（绘制时也按 id 去重，不会双重绘制）
        if (freshStrokes.isNotEmpty()) {
            freshStrokes = freshStrokes.filter { (element, _) -> page.elements.none { it.id == element.id } }
        }
    }
    val pointerEventToWorldTransform = remember(scale) {
        Matrix().apply {
            scale(1f / scale.coerceAtLeast(.001f), 1f / scale.coerceAtLeast(.001f))
        }
    }
    fun stylusPointerIndex(event: MotionEvent): Int = (0 until event.pointerCount).firstOrNull { index ->
        event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS ||
            event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
    } ?: -1
    fun local(event: MotionEvent, pointerIndex: Int, historyPosition: Int? = null): UPoint {
        val historical = historyPosition != null
        val h = historyPosition ?: 0
        fun axis(axis: Int): Float {
            return if (historical) event.getHistoricalAxisValue(axis, pointerIndex, h)
            else event.getAxisValue(axis, pointerIndex)
        }
        val hasTilt = event.device?.getMotionRange(MotionEvent.AXIS_TILT, event.source) != null
        val hasOrientation = event.device?.getMotionRange(MotionEvent.AXIS_ORIENTATION, event.source) != null
        val normalizedOrientation = if (!hasOrientation) -1f else {
            val rawOrientation = axis(MotionEvent.AXIS_ORIENTATION)
            val fullTurn = (Math.PI * 2.0).toFloat()
            ((rawOrientation % fullTurn) + fullTurn) % fullTurn
        }
        return UPoint(
            x = (if (historical) event.getHistoricalX(pointerIndex, h) else event.getX(pointerIndex)) / scale,
            y = (if (historical) event.getHistoricalY(pointerIndex, h) else event.getY(pointerIndex)) / scale,
            pressure = (if (historical) event.getHistoricalPressure(pointerIndex, h) else event.getPressure(pointerIndex))
                .coerceIn(0f, 1f),
            time = if (historical) event.getHistoricalEventTime(h) else event.eventTime,
            tilt = if (hasTilt) axis(MotionEvent.AXIS_TILT).coerceIn(0f, (Math.PI / 2.0).toFloat()) else -1f,
            orientation = normalizedOrientation
        )
    }
    fun historicalPoints(event: MotionEvent, pointerIndex: Int): List<UPoint> =
        List(event.historySize) { local(event, pointerIndex, it) }
    fun distinctInkPoints(points: List<UPoint>): List<UPoint> = points.fold(mutableListOf()) { result, point ->
        val previous = result.lastOrNull()
        if (previous == null || previous.x != point.x || previous.y != point.y || previous.time != point.time) {
            result += point
        }
        result
    }
    fun replace(element: CanvasElement) {
        onElementsChanged(page.elements.map { if (it.id == element.id) element else it })
    }
    fun add(element: CanvasElement) = onElementsChanged(page.elements + element)
    // 橡皮擦：沿滑动轨迹按橡皮大小采样，命中的未锁定元素一次性移除，
    // 支持点按与连续滑动两种擦除方式。
    fun queueInkRecognition(
        elementId: String,
        samples: List<InkSample>
    ) {
        if (samples.size < 2) return

        pendingInkRecognition =
            pendingInkRecognition + PendingInkRecognition(
                elementId = elementId,
                samples = samples
            )

        // 这里只取消“等待停笔”的计时任务，
        // 不再取消已经开始执行的 ML Kit 识别。
        inkDebounceJob?.cancel()

        inkDebounceJob = recognitionScope.launch {
            delay(INK_RECOGNITION_IDLE_MS)

            val batch = pendingInkRecognition
            pendingInkRecognition = emptyList()

            if (batch.isNotEmpty()) {
                // 创建一个独立识别任务。
                // 后续继续书写只会重置 debounce，不会取消这里。
                recognitionScope.launch {
                    // 多批识别串行执行，避免结果同时回写导致互相覆盖。
                    inkRecognitionMutex.withLock {
                        val batchElementIds =
                            batch.mapTo(hashSetOf()) { it.elementId }

                        // 识别结果只保存在这批最后一个笔迹元素中，
                        // 避免搜索和 RAG 重复索引同一段文字。
                        val semanticAnchorId =
                            batch.last().elementId

                        Log.d(
                            "InkRecognition",
                            "Recognizing batch: strokeCount=${batch.size}, " +
                                    "pointCount=${batch.sumOf { it.samples.size }}"
                        )

                        DeviceInkRecognizer.recognize(
                            strokes = batch.map { it.samples },

                            // 英文测试使用 en-AU；
                            // 中文测试使用 zh-Hani-CN。
                            languageTag = "zh-Hani-CN"
                        )
                            .onSuccess { rawText ->
                                val text = rawText.trim()

                                if (text.isEmpty()) {
                                    Log.w(
                                        "InkRecognition",
                                        "Batch recognition returned empty text"
                                    )
                                    return@onSuccess
                                }

                                // 使用识别完成时最新的页面元素，
                                // 确保识别过程中新增的笔迹不会丢失。
                                val updatedElements =
                                    penElementsSnapshot.map { element ->
                                        when {
                                            element !is InkElement ->
                                                element

                                            element.id == semanticAnchorId ->
                                                element.copy(
                                                    recognizedText = text
                                                )

                                            element.id in batchElementIds ->
                                                element.copy(
                                                    recognizedText = ""
                                                )

                                            else ->
                                                element
                                        }
                                    }

                                penElementsSnapshot = updatedElements
                                onElementsChanged(updatedElements)

                                Log.d(
                                    "InkRecognition",
                                    "Batch recognition succeeded: " +
                                            "text=[$text], " +
                                            "strokeCount=${batch.size}"
                                )
                            }
                            .onFailure { error ->
                                if (error is CancellationException) {
                                    Log.d(
                                        "InkRecognition",
                                        "Recognition cancelled because canvas was closed"
                                    )
                                } else {
                                    Log.e(
                                        "InkRecognition",
                                        "Batch recognition failed",
                                        error
                                    )
                                }
                            }
                    }
                }
            }
        }
    }

    fun eraseAlong(from: UPoint, to: UPoint) {
        val distance = hypot(to.x - from.x, to.y - from.y)
        val step = (eraserSize / 2f).coerceAtLeast(4f)
        val steps = (distance / step).toInt().coerceIn(0, 32)
        val doomed = mutableSetOf<String>()
        for (i in 0..steps) {
            val t = if (steps == 0) 0f else i / steps.toFloat()
            val x = from.x + (to.x - from.x) * t
            val y = from.y + (to.y - from.y) * t
            page.elements.forEach { element ->
                if (!element.locked && element.frame.contains(x, y, eraserSize)) doomed += element.id
            }
        }
        if (doomed.isNotEmpty()) onElementsChanged(page.elements.filterNot { it.id in doomed })
    }
    fun selectedBounds(): UFrame? {
        val selected = page.elements.filter { it.id in selection.elementIds }
        if (selected.isEmpty()) return null
        val left = selected.minOf { it.frame.left }; val top = selected.minOf { it.frame.top }
        val right = selected.maxOf { it.frame.right }; val bottom = selected.maxOf { it.frame.bottom }
        return UFrame(left, top, right - left, bottom - top)
    }

    // 选中反馈只保留用户画出的自由套索，不再叠加矩形变换框。
    val lassoAlpha by animateFloatAsState(
        targetValue = if (selection.pageId == page.id && selection.lasso.size > 1) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "lassoAlpha"
    )

    Box(
        modifier = modifier
            .background(Color.White)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                // 触控笔悬停预览：笔尖接近屏幕（未接触）时跟踪悬停位置。
                // 仅在 Initial 阶段观察，不消费事件，不影响书写与手势。
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val stylus = event.changes.firstOrNull {
                            it.type == PointerType.Stylus || it.type == PointerType.Eraser
                        }
                        hoverPoint = when {
                            stylus == null -> hoverPoint
                            stylus.pressed -> null
                            event.type == PointerEventType.Exit -> null
                            else -> stylus.position
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val grid = 36f * scale
            when (page.background) {
                "grid" -> {
                    var x = 0f
                    while (x < size.width) { drawLine(Color(0xFFE3E5E8), Offset(x, 0f), Offset(x, size.height), 1f); x += grid }
                    var y = 0f
                    while (y < size.height) { drawLine(Color(0xFFE3E5E8), Offset(0f, y), Offset(size.width, y), 1f); y += grid }
                }
                "rule" -> {
                    var y = grid
                    while (y < size.height) { drawLine(Color(0xFFE3E5E8), Offset(0f, y), Offset(size.width, y), 1f); y += grid }
                }
            }
            page.elements.sortedBy { it.zIndex }.forEach { element ->
                when (element) {
                    is InkElement -> if (
                        element.brushId == PRESSURE_PEN_BRUSH_ID && element.encodedInputs.isNotBlank()
                    ) {
                        pressureStrokes[element.id]?.let { stroke ->
                            if (element.inputsArePageCoordinates && element.inputBounds != null) {
                                PressurePenEngine.drawPageStroke(
                                    drawContext.canvas.nativeCanvas,
                                    stroke,
                                    scale,
                                    element.frame,
                                    element.inputBounds
                                )
                            } else {
                                PressurePenEngine.draw(
                                    drawContext.canvas.nativeCanvas, stroke, scale,
                                    element.frame.left, element.frame.top
                                )
                            }
                        }
                    } else element.strokes.forEach { stroke ->
                        if (stroke.size > 1) {
                            // 笔迹美化：高斯去抖 + Catmull-Rom 平滑，画笔按 USI 压感变宽
                            drawBeautifiedStroke(
                                points = stroke,
                                toScreen = {
                                    Offset(
                                        (element.frame.left + it.x) * scale,
                                        (element.frame.top + it.y) * scale
                                    )
                                },
                                color = Color(element.color),
                                baseWidthPx = element.strokeWidth * scale,
                                opacity = element.opacity,
                                pressureSensitive = element.brushId != LEGACY_HIGHLIGHTER_BRUSH_ID
                            )
                        }
                    }
                    is MaskingTapeElement -> if (!element.revealed) {
                        drawRoundRect(
                            Color(element.color), Offset(element.frame.left * scale, element.frame.top * scale),
                            Size(element.frame.width * scale, element.frame.height * scale),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f * scale)
                        )
                    }
                    else -> Unit
                }
            }
            // 刚完成、尚未进入文档状态的钢笔笔迹在此原位补画（同一 Stroke 对象、
            // 同一变换，与提交后的渲染像素级一致），避免湿墨→干墨交接闪烁。
            freshStrokes.forEach { (element, stroke) ->
                if (page.elements.none { it.id == element.id }) {
                    PressurePenEngine.drawPageStroke(
                        drawContext.canvas.nativeCanvas, stroke, scale,
                        element.frame, element.inputBounds ?: element.frame
                    )
                }
            }
            fun drawTransient(points: List<UPoint>, color: Color, width: Float, opacity: Float, pressureSensitive: Boolean) {
                if (points.size > 1) {
                    // 实时笔迹美化：与提交后的渲染走同一条路径，保证落笔前后位置一致
                    drawBeautifiedStroke(
                        points = points,
                        toScreen = { Offset(it.x * scale, it.y * scale) },
                        color = color,
                        baseWidthPx = width * scale,
                        opacity = opacity,
                        pressureSensitive = pressureSensitive
                    )
                }
            }
            when (tool) {
                EditorTool.Brush -> drawTransient(
                    activePath,
                    Color(penColor),
                    penWidth * 1.6f,
                    penOpacity,
                    pressureSensitive = true
                )
                EditorTool.Highlighter -> drawTransient(
                    activePath,
                    Color(penColor),
                    penWidth * 4f,
                    .35f,
                    pressureSensitive = false
                )
                EditorTool.Laser -> drawTransient(
                    laserPath,
                    Color.Red,
                    5f,
                    .72f,
                    pressureSensitive = false
                )
                EditorTool.Text -> if (activePath.size > 1) {
                    val start = activePath.first(); val end = activePath.last()
                    val left = min(start.x, end.x) * scale
                    val top = min(start.y, end.y) * scale
                    val width = abs(end.x - start.x) * scale
                    val height = abs(end.y - start.y) * scale
                    drawRoundRect(
                        color = selectionColor.copy(alpha = .12f),
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
                    )
                    drawRoundRect(
                        color = selectionColor,
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))
                        )
                    )
                }
                EditorTool.Shape -> if (activePath.size > 1) {
                    val start = Offset(activePath.first().x * scale, activePath.first().y * scale)
                    val end = Offset(activePath.last().x * scale, activePath.last().y * scale)
                    val left = min(start.x, end.x)
                    val top = min(start.y, end.y)
                    val previewSize = Size(abs(end.x - start.x), abs(end.y - start.y))
                    val previewColor = Color(penColor)
                    drawDimensionalShape(
                        shape = shapeType,
                        topLeft = Offset(left, top),
                        size = previewSize,
                        start = start,
                        end = end,
                        color = previewColor,
                        width = 3f * scale,
                        lineStyle = shapeLineStyle,
                        dimension = shapeDimension
                    )
                }
                EditorTool.Tape -> if (activePath.size > 1) {
                    val start = activePath.first(); val end = activePath.last()
                    drawRoundRect(
                        Color(0xFFE8DEF8).copy(alpha = .78f),
                        Offset(min(start.x, end.x) * scale, min(start.y, end.y) * scale),
                        Size(abs(end.x - start.x) * scale, abs(end.y - start.y) * scale),
                        androidx.compose.ui.geometry.CornerRadius(8f * scale)
                    )
                }
                EditorTool.Table -> if (activePath.size > 1) {
                    val start = activePath.first(); val end = activePath.last()
                    val left = min(start.x, end.x) * scale
                    val top = min(start.y, end.y) * scale
                    val width = abs(end.x - start.x) * scale
                    val height = abs(end.y - start.y) * scale
                    val previewColor = tablePreviewColor
                    if (tableHeaderRow && tableRows > 0) {
                        drawRect(
                            previewColor.copy(alpha = .72f), Offset(left, top),
                            Size(width, height / tableRows)
                        )
                    }
                    if (tableHeaderColumn && tableColumns > 0) {
                        drawRect(
                            previewColor.copy(alpha = .72f), Offset(left, top),
                            Size(width / tableColumns, height)
                        )
                    }
                    drawRect(previewColor, Offset(left, top), Size(width, height), style = Stroke(1.5f * scale))
                    for (column in 1 until tableColumns) {
                        val x = left + width * column / tableColumns
                        drawLine(previewColor, Offset(x, top), Offset(x, top + height), 1.5f * scale)
                    }
                    for (row in 1 until tableRows) {
                        val y = top + height * row / tableRows
                        drawLine(previewColor, Offset(left, y), Offset(left + width, y), 1.5f * scale)
                    }
                }
                else -> Unit
            }
            if (selection.pageId == page.id && selection.lasso.size > 1 && selectedStickerSource == null) {
                val path = Path().apply {
                    moveTo(selection.lasso.first().x * scale, selection.lasso.first().y * scale)
                    selection.lasso.drop(1).forEach { lineTo(it.x * scale, it.y * scale) }
                    if (selection.phase == GesturePhase.SelectionActive) close()
                }
                drawPath(path, selectionColor.copy(alpha = lassoAlpha), style = Stroke(
                    width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx()))
                ))
            }
        }

        page.elements.sortedBy { it.zIndex }.forEach { element ->
            // P2: 元素新增时 fade+scale 入场动画；用 key() 包裹确保切换工具时状态不重置
            key(element.id) {
            var entered by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { entered = true }
            val enterAlpha by animateFloatAsState(
                targetValue = if (entered) 1f else 0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "enterAlpha"
            )
            val enterScale by animateFloatAsState(
                targetValue = if (entered) 1f else 0.82f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "enterScale"
            )
            val renderedElement: CanvasElement =
                if (displayedSelectedSticker?.id == element.id) displayedSelectedSticker ?: element
                else element
            val common = Modifier
                .offset(
                    with(density) { (renderedElement.frame.left * scale).toDp() },
                    with(density) { (renderedElement.frame.top * scale).toDp() }
                )
                .width(with(density) { (renderedElement.frame.width * scale).toDp() })
                .height(with(density) { (renderedElement.frame.height * scale).toDp() })
                .graphicsLayer {
                    rotationZ = renderedElement.rotation
                    alpha = enterAlpha
                    scaleX = enterScale
                    scaleY = enterScale
                }
                .zIndex(
                    renderedElement.zIndex.toFloat() + when {
                        // 选中的文本/表格提到手势画布(20f)之上，
                        // 变换套件中心镂空后点击才能落到内容上直接编辑
                        displayedSelectedSticker?.id == renderedElement.id &&
                            (renderedElement is TextElement || renderedElement is TableElement) -> 30f
                        tool == EditorTool.Text && renderedElement is TextElement -> 30f
                        tool == EditorTool.Table && renderedElement is TableElement -> 30f
                        tool == EditorTool.Sticky && renderedElement is StickyNoteElement -> 30f
                        else -> 0f
                    }
                )
            when (renderedElement) {
                is TextElement -> EditableTextElement(
                    renderedElement, tool,
                    selected = displayedSelectedSticker?.id == renderedElement.id,
                    modifier = common,
                ) { replace(it) }
                is TableElement -> EditableTableElement(
                    renderedElement, tool,
                    selected = displayedSelectedSticker?.id == renderedElement.id,
                    modifier = common
                ) { replace(it) }
                is FormulaElement -> FormulaElementContent(
                    renderedElement,
                    modifier = common,
                    onEdit = { onEditFormula(renderedElement) }
                )
                is PlotElement -> PlotElementContent(
                    renderedElement,
                    modifier = common,
                    onEdit = { onEditPlot(renderedElement) }
                )
                // 形状作为独立 composable 渲染并携带自己的 zIndex，
                // 才能与文本/表格/图片等参与同一套"上移/下移一层"层级体系
                is ShapeElement -> Canvas(common) {
                    val frameLeft = renderedElement.frame.left
                    val frameTop = renderedElement.frame.top
                    val start = if (renderedElement.startX != null && renderedElement.startY != null) {
                        Offset((renderedElement.startX - frameLeft) * scale, (renderedElement.startY - frameTop) * scale)
                    } else Offset.Zero
                    val end = if (renderedElement.endX != null && renderedElement.endY != null) {
                        Offset((renderedElement.endX - frameLeft) * scale, (renderedElement.endY - frameTop) * scale)
                    } else Offset(size.width, size.height)
                    renderedElement.fillColor?.let { drawRect(Color(it), Offset.Zero, size) }
                    drawDimensionalShape(
                        shape = renderedElement.shape,
                        topLeft = Offset.Zero,
                        size = size,
                        start = start,
                        end = end,
                        color = Color(renderedElement.strokeColor),
                        width = renderedElement.strokeWidth * scale,
                        lineStyle = renderedElement.lineStyle,
                        dimension = renderedElement.dimension
                    )
                }
                is ImageElement -> UnifiedImage(renderedElement.source, common.clip(MaterialTheme.shapes.medium))
                is ImageCarouselElement -> UnifiedImageCarousel(renderedElement.sources, common)
                is StickyNoteElement -> EditableStickyElement(renderedElement, tool, common) { replace(it) }
                is StickerElement -> StickerElementContent(
                    element = renderedElement,
                    modifier = common,
                    fontSize = (min(renderedElement.frame.width, renderedElement.frame.height) * scale * .5f)
                )
                is AttachmentElement -> Surface(common, shape = MaterialTheme.shapes.large, tonalElevation = 3.dp) {
                    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.CenterStart) {
                        androidx.compose.material3.Icon(Icons.Filled.AttachFile, null, Modifier.align(Alignment.CenterStart))
                        Text(renderedElement.displayName, Modifier.padding(start = 34.dp), maxLines = 2)
                    }
                }
                is AudioMarkerElement -> Surface(common, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(Icons.Filled.AudioFile, "录音")
                    }
                }
                is MaskingTapeElement -> if (renderedElement.revealed) {
                    Box(common.pointerInteropFilter { event ->
                        if (event.actionMasked == MotionEvent.ACTION_UP) replace(renderedElement.copy(revealed = false))
                        true
                    })
                }
                else -> Unit
            }
            } // key(element.id)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(20f)
                .pointerInteropFilter { event ->
                    // Steel pen input is handled only by AndroidX Ink's authoring layer.
                    if (tool == EditorTool.Pen) return@pointerInteropFilter false
                    val stylusIndex = stylusPointerIndex(event)
                    // 手掌与触控笔同时接触时，继续追踪触控笔；只有纯手指多点事件才交给缩放。
                    if (event.pointerCount >= 2 && stylusIndex < 0) {
                        val distance = if (event.pointerCount > 1) {
                            val dx = event.getX(0) - event.getX(1); val dy = event.getY(0) - event.getY(1)
                            kotlin.math.sqrt(dx * dx + dy * dy)
                        } else 0f
                        when (event.actionMasked) {
                            MotionEvent.ACTION_POINTER_DOWN -> pinchDistance = distance
                            MotionEvent.ACTION_MOVE -> pinchDistance = distance
                            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> pinchDistance = 0f
                        }
                        return@pointerInteropFilter false
                    }
                    val pointerIndex = if (stylusIndex >= 0) stylusIndex else event.actionIndex.coerceIn(0, event.pointerCount - 1)
                    val point = local(event, pointerIndex)
                    val action = when {
                        event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && pointerIndex == event.actionIndex -> MotionEvent.ACTION_DOWN
                        event.actionMasked == MotionEvent.ACTION_POINTER_UP && pointerIndex == event.actionIndex -> MotionEvent.ACTION_UP
                        else -> event.actionMasked
                    }
                    when (action) {
                        MotionEvent.ACTION_DOWN -> {
                            gestureStart = point; lastPoint = point
                            when (tool) {
                                EditorTool.Hand, EditorTool.Zoom -> return@pointerInteropFilter false
                                EditorTool.Lasso -> {
                                    val bounds = selectedBounds()
                                    val lassoHit = selection.lasso.size >= 3 &&
                                        pointInPolygon(point.x, point.y, selection.lasso)
                                    movingSelection = selection.active && selection.pageId == page.id &&
                                        (lassoHit || (selection.lasso.isEmpty() && bounds?.contains(point.x, point.y, 14f) == true))
                                    if (movingSelection) {
                                        onSelectionChanged(selection.copy(phase = GesturePhase.Transforming))
                                    } else if (selectionKinds.isNotEmpty()) {
                                        gestureLasso = listOf(point)
                                        onSelectionChanged(UnifiedSelection(page.id, emptySet(), gestureLasso, GesturePhase.DrawingLasso))
                                    }
                                }
                                EditorTool.Eraser -> eraseAlong(point, point)
                                EditorTool.Text -> activePath = listOf(point)
                                EditorTool.Sticky -> add(StickyNoteElement(
                                    pageId = page.id, frame = UFrame(point.x, point.y, 260f, 220f),
                                    color = stickyColor, style = stickyStyle
                                ))
                                EditorTool.Sticker -> {
                                    val hit = page.elements
                                        .filterIsInstance<StickerElement>()
                                        .sortedByDescending { it.zIndex }
                                        .firstOrNull { !it.locked && it.frame.contains(point.x, point.y, 8f) }
                                    if (hit != null) {
                                        onSelectionChanged(
                                            UnifiedSelection(
                                                pageId = page.id,
                                                elementIds = setOf(hit.id),
                                                lasso = emptyList(),
                                                phase = GesturePhase.SelectionActive
                                            )
                                        )
                                    } else {
                                        // 按素材原始宽高比放置，而不是固定 1:1
                                        val resourceId = context.resources.getIdentifier(
                                            sticker, "drawable", context.packageName
                                        )
                                        val aspect = if (resourceId != 0) {
                                            val bounds = android.graphics.BitmapFactory.Options()
                                                .apply { inJustDecodeBounds = true }
                                            android.graphics.BitmapFactory.decodeResource(
                                                context.resources, resourceId, bounds
                                            )
                                            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                                                bounds.outHeight.toFloat() / bounds.outWidth
                                            } else 1f
                                        } else 1f
                                        val width = 140f
                                        val height = (width * aspect).coerceIn(48f, 320f)
                                        val created = StickerElement(
                                            pageId = page.id,
                                            frame = UFrame(point.x, point.y, width, height),
                                            sticker = sticker,
                                            color = stickerColor,
                                            style = stickerStyle
                                        )
                                        add(created)
                                        onSelectionChanged(
                                            UnifiedSelection(
                                                pageId = page.id,
                                                elementIds = setOf(created.id),
                                                lasso = emptyList(),
                                                phase = GesturePhase.SelectionActive
                                            )
                                        )
                                    }
                                }
                                EditorTool.Image, EditorTool.Camera -> onRequestImage(point)
                                EditorTool.Brush, EditorTool.Highlighter -> activePath = listOf(point)
                                EditorTool.Laser -> laserPath = listOf(point)
                                else -> activePath = listOf(point)
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val previous = lastPoint ?: point
                            if (tool == EditorTool.Lasso) {
                                if (movingSelection) {
                                    val dx = point.x - previous.x; val dy = point.y - previous.y
                                    onElementsChanged(page.elements.map { element ->
                                        if (element.id !in selection.elementIds || (element.locked && !selectLocked)) element
                                        else element.withFrame(element.frame.translated(dx, dy))
                                    })
                                    onSelectionChanged(selection.copy(
                                        lasso = selection.lasso.map { it.copy(x = it.x + dx, y = it.y + dy) },
                                        phase = GesturePhase.Transforming
                                    ))
                                } else if (selectionKinds.isNotEmpty()) {
                                    val lasso = if (rectangularLasso) {
                                        val start = gestureStart ?: point
                                        listOf(start, UPoint(point.x, start.y), point, UPoint(start.x, point.y), start)
                                    } else gestureLasso + point
                                    gestureLasso = lasso
                                    onSelectionChanged(selection.copy(pageId = page.id, lasso = lasso, phase = GesturePhase.DrawingLasso))
                                }
                            } else when (tool) {
                                EditorTool.Brush, EditorTool.Highlighter -> activePath = activePath + point
                                EditorTool.Laser -> laserPath = laserPath + point
                                EditorTool.Eraser -> eraseAlong(previous, point)
                                EditorTool.Text -> activePath = listOf(gestureStart ?: previous, point)
                                EditorTool.Hand, EditorTool.Zoom,
                                EditorTool.Sticky, EditorTool.Sticker, EditorTool.Image, EditorTool.Camera -> Unit
                                else -> activePath = activePath + point
                            }
                            lastPoint = point
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            when (tool) {
                                EditorTool.Lasso -> if (movingSelection) {
                                    onSelectionChanged(selection.copy(phase = GesturePhase.SelectionActive))
                                } else if (gestureLasso.size >= 3 && selectionKinds.isNotEmpty()) {
                                    val closed = smoothClosed(gestureLasso + point)
                                    val selected = page.elements.filter { element ->
                                        val allowed = element.kind in selectionKinds && (!element.locked || selectLocked)
                                        val hit = if (fullyEnclosed) {
                                            listOf(
                                                element.frame.left to element.frame.top, element.frame.right to element.frame.top,
                                                element.frame.left to element.frame.bottom, element.frame.right to element.frame.bottom
                                            ).all { (x, y) -> pointInPolygon(x, y, closed) }
                                        } else pointInPolygon(element.frame.centerX, element.frame.centerY, closed)
                                        allowed && hit
                                    }.map { it.id }.toSet()
                                    onSelectionChanged(UnifiedSelection(page.id, selected, closed, if (selected.isEmpty()) GesturePhase.Idle else GesturePhase.SelectionActive))
                                }
                                EditorTool.Text -> {
                                    val start = gestureStart ?: point
                                    val draggedWidth = abs(point.x - start.x)
                                    val draggedHeight = abs(point.y - start.y)
                                    val click = draggedWidth < 12f && draggedHeight < 12f
                                    val frame = UFrame(
                                        left = min(start.x, point.x),
                                        top = min(start.y, point.y),
                                        width = if (click) 320f else draggedWidth.coerceAtLeast(120f),
                                        height = if (click) 100f else draggedHeight.coerceAtLeast(64f)
                                    )
                                    val created = TextElement(pageId = page.id, frame = frame, style = textStyle)
                                    add(created)
                                    // 放上画布即选中，立刻显示移动/缩放/旋转/删除套件
                                    onSelectionChanged(
                                        UnifiedSelection(page.id, setOf(created.id), emptyList(), GesturePhase.SelectionActive)
                                    )
                                }
                                EditorTool.Brush, EditorTool.Highlighter -> if (activePath.size >= 2) {
                                    val points = activePath + point
                                    val left = points.minOf { it.x }; val top = points.minOf { it.y }
                                    val normalized = points.map { it.copy(x = it.x - left, y = it.y - top) }
                                    val width = when (tool) { EditorTool.Brush -> penWidth * 1.6f; EditorTool.Highlighter -> penWidth * 4f; else -> penWidth }
                                    val opacity = if (tool == EditorTool.Highlighter) .35f else penOpacity
                                    val newInk = InkElement(
                                        pageId = page.id, frame = UFrame(left, top, (points.maxOf { it.x } - left).coerceAtLeast(4f), (points.maxOf { it.y } - top).coerceAtLeast(4f)),
                                        strokes = listOf(normalized), color = penColor, strokeWidth = width, opacity = opacity,
                                        brushId = if (tool == EditorTool.Highlighter) LEGACY_HIGHLIGHTER_BRUSH_ID else "legacy"
                                    )

                                    val committedElements = penElementsSnapshot + newInk

                                    penElementsSnapshot = committedElements
                                    onElementsChanged(committedElements)  // 荧光笔不参与语义识别，避免标记线污染搜索和 RAG。
                                    if (tool == EditorTool.Brush) {
                                        queueInkRecognition(
                                            elementId = newInk.id,
                                            samples = points.map {
                                                InkSample(
                                                    x = it.x,
                                                    y = it.y,
                                                    timestampMillis = it.time
                                                )
                                            }
                                        )
                                    }
                                }

                                EditorTool.Shape, EditorTool.Tape, EditorTool.Table -> {
                                    val start = gestureStart ?: point
                                    val left = min(start.x, point.x); val top = min(start.y, point.y)
                                    val frame = UFrame(left, top, max(80f, abs(point.x - start.x)), max(56f, abs(point.y - start.y)))
                                    when (tool) {
                                        EditorTool.Shape -> {
                                            val directional = shapeType == "line" || shapeType == "arrow"
                                            val shapeFrame = UFrame(
                                                left, top,
                                                abs(point.x - start.x).coerceAtLeast(4f),
                                                abs(point.y - start.y).coerceAtLeast(4f)
                                            )
                                            add(ShapeElement(
                                                pageId = page.id,
                                                frame = shapeFrame,
                                                shape = shapeType,
                                                strokeColor = penColor,
                                                startX = if (directional) start.x else null,
                                                startY = if (directional) start.y else null,
                                                endX = if (directional) point.x else null,
                                                endY = if (directional) point.y else null,
                                                lineStyle = shapeLineStyle,
                                                dimension = shapeDimension
                                            ))
                                        }
                                        EditorTool.Tape -> add(MaskingTapeElement(pageId = page.id, frame = frame))
                                        EditorTool.Table -> {
                                            val created = TableElement(
                                                pageId = page.id, frame = frame, rows = tableRows, columns = tableColumns,
                                                headerRow = tableHeaderRow, headerColumn = tableHeaderColumn,
                                                borderColor = tableColor
                                            )
                                            add(created)
                                            // 放上画布即选中，立刻显示移动/缩放/旋转/删除套件
                                            onSelectionChanged(
                                                UnifiedSelection(page.id, setOf(created.id), emptyList(), GesturePhase.SelectionActive)
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                                EditorTool.Laser -> laserPath = emptyList()
                                else -> Unit
                            }
                            activePath = emptyList(); gestureLasso = emptyList(); movingSelection = false; gestureStart = null; lastPoint = null
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            activePath = emptyList(); gestureLasso = emptyList(); laserPath = emptyList(); movingSelection = false
                            gestureStart = null; lastPoint = null; true
                        }
                        else -> true
                    }
                }
        ) {
            // 笔尖悬停预览：按当前笔刷显示落点位置与实际粗细
            val hover = hoverPoint
            if (hover != null) {
                fun preview(radius: Float, fill: Color, outline: Color) {
                    drawCircle(fill, radius, hover)
                    drawCircle(outline, radius, hover, style = Stroke(1.2.dp.toPx()))
                }
                when (tool) {
                    EditorTool.Pen -> preview(
                        (penWidth * scale / 2f).coerceAtLeast(2.5f),
                        Color(penColor).copy(alpha = .22f), Color(penColor).copy(alpha = .9f)
                    )
                    EditorTool.Brush -> preview(
                        (penWidth * 1.6f * scale / 2f).coerceAtLeast(2.5f),
                        Color(penColor).copy(alpha = .22f), Color(penColor).copy(alpha = .9f)
                    )
                    EditorTool.Highlighter -> preview(
                        (penWidth * 4f * scale / 2f).coerceAtLeast(3f),
                        Color(penColor).copy(alpha = .16f), Color(penColor).copy(alpha = .55f)
                    )
                    EditorTool.Eraser -> preview(
                        eraserSize * scale,
                        Color(0x26757575), Color(0xB3757575)
                    )
                    else -> Unit
                }
            }
        }

        if (tool == EditorTool.Pen) {
            Box(Modifier.fillMaxSize().zIndex(21f)) {
                InProgressStrokes(
                    defaultBrush = pressureBrush,
                    nextBrush = { currentPressureBrush.value },
                    pointerEventToWorldTransform = pointerEventToWorldTransform,
                    onStrokesFinished = { finishedStrokes ->
                        val captured = finishedStrokes.mapNotNull { stroke ->
                            PressurePenEngine.capture(stroke)?.let { stroke to it }
                        }
                        if (captured.isNotEmpty()) {
                            val newInk = captured.map { (stroke, result) ->
                                InkElement(
                                    pageId = page.id,
                                    frame = result.frame,
                                    strokes = emptyList(),
                                    color = result.color,
                                    strokeWidth = result.size,
                                    opacity = result.opacity,
                                    brushId = PRESSURE_PEN_BRUSH_ID,
                                    encodedInputs = result.encodedInputs,
                                    brushEpsilon = result.epsilon,
                                    inputsArePageCoordinates = true,
                                    inputBounds = result.frame
                                    // 提交的这一帧直接复用内存中的 Stroke，避免解码重建导致
                                    // 湿墨移除与干墨绘制之间出现一帧空隙（闪烁）。
                                ).also { strokeCache[it.id] = stroke }
                            }
                            val committedElements = penElementsSnapshot + newInk
                            penElementsSnapshot = committedElements
                            // 当前帧仅更新本地补画层（draw 级失效，开销极小，必定与湿墨
                            // 移除同帧生效）；含撤销栈与全局重组的文档提交推迟到下一帧。
                            freshStrokes = freshStrokes + newInk.mapIndexed { index, element ->
                                element to captured[index].first
                            }
                            recognitionScope.launch { onElementsChanged(committedElements) }

                            captured
                                .map { it.second }
                                .zip(newInk)
                                .forEach { (result, element) ->
                                    queueInkRecognition(
                                        elementId = element.id,
                                        samples = result.recognitionPoints.map {
                                            InkSample(
                                                x = it.x,
                                                y = it.y,
                                                timestampMillis = it.time
                                            )
                                        }
                                    )
                                }
                        }
                    }
                )
            }
        }

        val overlaySticker = displayedSelectedSticker
        if (overlaySticker != null && !overlaySticker.locked) {
            StickerTransformOverlay(
                selected = overlaySticker,
                scale = scale,
                cropMode = croppingStickerId == overlaySticker.id,
                cropDraft = cropDraft,
                cropEnabled = (overlaySticker as? StickerElement)?.let { stickerElement ->
                    remember(stickerElement.sticker) {
                        stickerElement.sticker.startsWith("/") ||
                            context.resources.getIdentifier(stickerElement.sticker, "drawable", context.packageName) != 0
                    }
                } ?: false,
                contentInteractive = overlaySticker is TextElement || overlaySticker is TableElement ||
                    overlaySticker is FormulaElement,
                styleEnabled = (overlaySticker as? StickerElement)?.sticker?.startsWith("/") == true,
                onApplyStyle = { style ->
                    (overlaySticker as? StickerElement)?.let { target ->
                        recognitionScope.launch {
                            val newPath = withContext(kotlinx.coroutines.Dispatchers.Default) {
                                StickerStyler.stylize(context, target.sticker, style)
                            }
                            if (newPath != null && newPath != target.sticker) {
                                onElementsChanged(page.elements.map {
                                    if (it.id == target.id && it is StickerElement) it.copy(sticker = newPath) else it
                                })
                            }
                        }
                    }
                },
                onTransformPreview = { frame, rotation ->
                    stickerTransformPreview = (stickerTransformPreview ?: selectedStickerSource)
                        ?.withFrame(frame)?.withRotation(rotation)
                },
                onTransformCommit = { frame, rotation ->
                    // frame 与 rotation 一起提交，避免单维度提交用旧快照覆盖另一维度
                    val updated = (stickerTransformPreview ?: selectedStickerSource)
                        ?.withFrame(frame)?.withRotation(rotation)
                    if (updated != null) {
                        onElementsChanged(page.elements.map { if (it.id == updated.id) updated else it })
                    }
                    stickerTransformPreview = null
                    onSelectionChanged(selection.copy(lasso = emptyList(), phase = GesturePhase.SelectionActive))
                },
                onDelete = {
                    onElementsChanged(page.elements.filterNot { it.id == overlaySticker.id })
                    stickerTransformPreview = null
                    croppingStickerId = null
                    onSelectionChanged(UnifiedSelection())
                },
                onLayerMove = { move ->
                    val updated = reorderCanvasElementLayers(
                        page.elements,
                        setOf(overlaySticker.id),
                        move
                    )
                    if (updated !== page.elements) onElementsChanged(updated)
                },
                onEnterCrop = {
                    (overlaySticker as? StickerElement)?.let { stickerElement ->
                        cropDraft = stickerElement.crop.sanitized()
                        croppingStickerId = stickerElement.id
                    }
                },
                onCropDraft = { cropDraft = it.sanitized() },
                onCropConfirm = {
                    val safeCrop = cropDraft.sanitized()
                    val updated = ((stickerTransformPreview ?: selectedStickerSource) as? StickerElement)?.let { base ->
                        val fullFrame = fullStickerFrame(base.frame, base.crop, base.rotation)
                        base.copy(
                            crop = safeCrop,
                            frame = croppedStickerFrame(fullFrame, safeCrop, base.rotation)
                        )
                    }
                    if (updated != null) {
                        onElementsChanged(page.elements.map { if (it.id == updated.id) updated else it })
                    }
                    stickerTransformPreview = null
                    croppingStickerId = null
                },
                onCropCancel = {
                    cropDraft = (overlaySticker as? StickerElement)?.crop?.sanitized()
                        ?: NormalizedCropRect.Full
                    croppingStickerId = null
                }
            )
        }
    }
}

private fun fullStickerFrame(
    croppedFrame: UFrame,
    crop: NormalizedCropRect,
    rotation: Float
): UFrame {
    val safe = crop.sanitized()
    if (safe == NormalizedCropRect.Full) return croppedFrame

    val fullWidth = croppedFrame.width / safe.width.coerceAtLeast(.001f)
    val fullHeight = croppedFrame.height / safe.height.coerceAtLeast(.001f)
    val cropLocalOffset = UPoint(
        x = ((safe.left + safe.right) * .5f - .5f) * fullWidth,
        y = ((safe.top + safe.bottom) * .5f - .5f) * fullHeight
    ).rotatedVector(rotation)
    val fullCenter = UPoint(
        croppedFrame.centerX - cropLocalOffset.x,
        croppedFrame.centerY - cropLocalOffset.y
    )
    return UFrame(
        left = fullCenter.x - fullWidth / 2f,
        top = fullCenter.y - fullHeight / 2f,
        width = fullWidth,
        height = fullHeight
    )
}

private fun croppedStickerFrame(
    fullFrame: UFrame,
    crop: NormalizedCropRect,
    rotation: Float
): UFrame {
    val safe = crop.sanitized()
    val localOffset = UPoint(
        x = ((safe.left + safe.right) * .5f - .5f) * fullFrame.width,
        y = ((safe.top + safe.bottom) * .5f - .5f) * fullFrame.height
    ).rotatedVector(rotation)
    val cropCenter = UPoint(
        fullFrame.centerX + localOffset.x,
        fullFrame.centerY + localOffset.y
    )
    val width = (fullFrame.width * safe.width).coerceAtLeast(48f)
    val height = (fullFrame.height * safe.height).coerceAtLeast(48f)
    return UFrame(
        left = cropCenter.x - width / 2f,
        top = cropCenter.y - height / 2f,
        width = width,
        height = height
    )
}

private fun UPoint.rotatedVector(degrees: Float): UPoint {
    if (degrees == 0f) return this
    val radians = degrees * PI.toFloat() / 180f
    val cosine = kotlin.math.cos(radians)
    val sine = kotlin.math.sin(radians)
    return UPoint(
        x = x * cosine - y * sine,
        y = x * sine + y * cosine
    )
}

private fun looksLikeMarkdownText(text: String): Boolean =
    Regex("(?m)^\\s{0,3}(?:#{1,6}\\s+|[-+*]\\s+|\\d+[.)]\\s+|>\\s*|```)|\\*\\*[^*]+\\*\\*|`[^`]+`|\\|.+\\|")
        .containsMatchIn(text)

@Composable
private fun EditableTextElement(
    element: TextElement,
    tool: EditorTool,
    selected: Boolean,
    modifier: Modifier,
    onChange: (TextElement) -> Unit
) {
    val requester = remember(element.id) { FocusRequester() }
    // 选中态（变换套件可见时）同样可编辑，不必切回文本工具
    val editable = tool == EditorTool.Text || selected
    LaunchedEffect(editable, element.id) { if (editable && element.text.isEmpty()) requester.requestFocus() }
    val elementTextStyle = TextStyle(
        color = Color(element.style.color), fontSize = element.style.fontSize.sp,
        fontFamily = composeTextFontFamily(element.style.fontFamily),
        fontWeight = if (element.style.bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (element.style.italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration = if (element.style.underline) TextDecoration.Underline else TextDecoration.None
    )
    if (editable) {
        BasicTextField(
            value = element.text,
            onValueChange = { onChange(element.copy(text = it)) },
            modifier = modifier.focusRequester(requester)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                .padding(8.dp),
            textStyle = elementTextStyle
        )
    } else if (element.markdown || looksLikeMarkdownText(element.text)) {
        StreamingMarkdownContent(
            markdown = element.text,
            streaming = false,
            modifier = modifier.clipToBounds().padding(8.dp),
            baseStyle = elementTextStyle,
            contentColor = Color(element.style.color)
        )
    } else {
        Text(
            text = element.text,
            modifier = modifier.clipToBounds().padding(8.dp),
            style = elementTextStyle
        )
    }
}

@Composable
private fun EditableStickyElement(element: StickyNoteElement, tool: EditorTool, modifier: Modifier, onChange: (StickyNoteElement) -> Unit) {
    val accent = Color(element.color)
    val solidContentColor = if (accent.luminance() > .55f) Color(0xFF202124) else Color.White
    val paperContentColor = if (accent.luminance() > .82f) Color(0xFF202124) else accent
    val darkerAccent = accent.copy(
        red = accent.red * 0.85f,
        green = accent.green * 0.85f,
        blue = accent.blue * 0.85f
    )
    val pinHeadColor = if (accent.luminance() > .42f) {
        darkerAccent
    } else {
        Color(
            red = (accent.red * .62f + .38f).coerceIn(0f, 1f),
            green = (accent.green * .62f + .38f).coerceIn(0f, 1f),
            blue = (accent.blue * .62f + .38f).coerceIn(0f, 1f),
            alpha = accent.alpha
        )
    }
    val pinIconColor = if (pinHeadColor.luminance() > .55f) Color(0xFF202124) else Color.White
    @Composable fun EditorBody(bodyModifier: Modifier, contentColor: Color) {
        val bodyStyle = MaterialTheme.typography.bodyLarge.copy(color = contentColor)
        if (tool == EditorTool.Sticky) {
            BasicTextField(
                value = element.text,
                onValueChange = { onChange(element.copy(text = it)) },
                modifier = bodyModifier,
                textStyle = bodyStyle,
                singleLine = false,
                minLines = 1,
                maxLines = Int.MAX_VALUE,
            )
        } else {
            // A read-only BasicTextField keeps an editor viewport and may collapse
            // overflowing content. Text gives sticky notes normal paragraph layout:
            // wrap to the element width and clip only at the frame edge, never add ….
            Text(
                text = element.text,
                modifier = bodyModifier,
                style = bodyStyle,
                softWrap = true,
                overflow = TextOverflow.Clip,
                maxLines = Int.MAX_VALUE,
            )
        }
    }
    when (element.style) {
        // 文件夹标签便签：顶部凸出标签页，更现代的索引标签
        "folder" -> Surface(
            modifier = modifier,
            color = Color.Transparent,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 4.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val tabHeight = size.height * .20f
                    val tabWidth = size.width * .42f
                    val radius = 12f
                    // 标签页
                    drawRoundRect(
                        color = darkerAccent,
                        topLeft = Offset.Zero,
                        size = Size(tabWidth, tabHeight * 1.2f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius)
                    )
                    // 主体
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(0f, tabHeight * .55f),
                        size = Size(size.width, size.height - tabHeight * .55f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f, 16f)
                    )
                    // 标签与主体之间的阴影线
                    drawRect(
                        color = darkerAccent.copy(alpha = .5f),
                        topLeft = Offset(0f, tabHeight * .55f),
                        size = Size(size.width, 4f)
                    )
                }
                EditorBody(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 46.dp, bottom = 14.dp), solidContentColor)
            }
        }
        // 图钉便签：金属图钉 + 纸张压痕
        "pin" -> Surface(
            modifier = modifier,
            color = accent,
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 5.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                EditorBody(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 14.dp), solidContentColor)
                // 图钉压痕阴影
                Canvas(
                    Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(44.dp)
                ) {
                    drawCircle(color = Color.Black.copy(alpha = .12f), radius = size.minDimension * .45f)
                }
                // 金属图钉头
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(34.dp),
                    shape = CircleShape,
                    color = pinHeadColor,
                    shadowElevation = 3.dp
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = 28f },
                            tint = pinIconColor
                        )
                    }
                }
            }
        }
        // 回形针便签：带金属回形针的纸张
        "paperclip" -> Surface(
            modifier = modifier,
            color = accent,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, darkerAccent.copy(alpha = .42f)),
            shadowElevation = 4.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxWidth().height(42.dp)) {
                    drawLine(
                        color = darkerAccent.copy(alpha = .24f),
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 1f
                    )
                }
                EditorBody(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 14.dp),
                    solidContentColor
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 4.dp)
                        .size(36.dp)
                        .graphicsLayer { rotationZ = -26f },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Filled.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = solidContentColor.copy(alpha = .88f)
                    )
                }
            }
        }
        // 撕边纸：上下不规则纸边，适合临时摘录与手账批注。
        "torn" -> Surface(
            modifier = modifier,
            color = Color.Transparent,
            shape = RoundedCornerShape(6.dp),
            shadowElevation = 3.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val tooth = size.width / 12f
                    val tear = minOf(size.height * .06f, 12f)
                    val paper = Path().apply {
                        moveTo(0f, tear)
                        for (index in 0..12) {
                            lineTo((index * tooth).coerceAtMost(size.width), if (index % 2 == 0) tear else 0f)
                        }
                        lineTo(size.width, size.height - tear)
                        for (index in 12 downTo 0) {
                            lineTo(
                                (index * tooth).coerceAtMost(size.width),
                                if (index % 2 == 0) size.height - tear else size.height
                            )
                        }
                        close()
                    }
                    drawPath(paper, accent)
                    drawLine(
                        color = darkerAccent.copy(alpha = .22f),
                        start = Offset(size.width * .08f, size.height * .18f),
                        end = Offset(size.width * .92f, size.height * .18f),
                        strokeWidth = 2f
                    )
                }
                EditorBody(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 22.dp),
                    solidContentColor
                )
            }
        }
        // 对话气泡：正文区域与尾巴一体绘制，适合评论与问答。
        "speech" -> Surface(
            modifier = modifier,
            color = Color.Transparent,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 3.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val tailHeight = size.height * .18f
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height - tailHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(22f, 22f)
                    )
                    val tail = Path().apply {
                        moveTo(size.width * .18f, size.height - tailHeight - 2f)
                        lineTo(size.width * .34f, size.height - tailHeight - 2f)
                        lineTo(size.width * .18f, size.height)
                        close()
                    }
                    drawPath(tail, accent)
                }
                EditorBody(
                    Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 38.dp),
                    solidContentColor
                )
            }
        }
        // 书签卡：右侧 V 形缺口与左侧强调带，区别于普通矩形便签。
        "bookmark" -> Surface(
            modifier = modifier,
            color = Color.Transparent,
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            shadowElevation = 4.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val notchDepth = size.width * .16f
                    val card = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, size.height * .34f)
                        lineTo(size.width - notchDepth, size.height * .5f)
                        lineTo(size.width, size.height * .66f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(card, accent)
                    drawRoundRect(
                        color = darkerAccent,
                        topLeft = Offset(size.width * .08f, size.height * .08f),
                        size = Size(size.width * .07f, size.height * .62f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                    )
                }
                EditorBody(
                    Modifier.fillMaxSize().padding(start = 32.dp, end = 24.dp, top = 16.dp, bottom = 16.dp),
                    solidContentColor
                )
            }
        }
        // 顶部线圈便签：装订带、穿孔与线圈组成独立记事本造型。
        "notebook" -> Surface(
            modifier = modifier,
            color = accent,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, darkerAccent.copy(alpha = .35f)),
            shadowElevation = 4.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxWidth().height(38.dp)) {
                    drawRoundRect(
                        color = darkerAccent.copy(alpha = .42f),
                        topLeft = Offset(0f, size.height * .28f),
                        size = Size(size.width, size.height * .72f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                    )
                    val spacing = size.width / 6f
                    for (index in 1..5) {
                        val x = spacing * index
                        drawCircle(
                            color = solidContentColor.copy(alpha = .68f),
                            radius = 4f,
                            center = Offset(x, size.height * .58f)
                        )
                        drawLine(
                            color = solidContentColor.copy(alpha = .82f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height * .55f),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                    }
                }
                EditorBody(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 14.dp),
                    solidContentColor
                )
            }
        }
        // 经典便签：顶部半透明胶带 + 底部阴影
        else -> Surface(
            modifier = modifier,
            color = accent,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 4.dp
        ) {
            Box(Modifier.fillMaxSize()) {
                // 顶部胶带
                Canvas(
                    Modifier.align(Alignment.TopCenter).padding(top = 8.dp).fillMaxWidth(.55f).height(22.dp)
                ) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = .38f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                }
                EditorBody(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 38.dp, bottom = 14.dp), solidContentColor)
            }
        }
    }
}

@Composable
private fun StickerElementContent(element: StickerElement, modifier: Modifier, fontSize: Float) {
    val context = LocalContext.current
    // DIY 抠图贴纸以绝对文件路径存储；内置素材是 drawable 资源名
    val isDiyFile = remember(element.sticker) { element.sticker.startsWith("/") }
    val stickerResource = remember(context, element.sticker) {
        if (isDiyFile) 0
        else context.resources.getIdentifier(element.sticker, "drawable", context.packageName)
    }
    val stickerBitmap: ImageBitmap? = when {
        isDiyFile -> remember(element.sticker) {
            BitmapFactory.decodeFile(element.sticker)?.asImageBitmap()
        }
        stickerResource != 0 -> ImageBitmap.imageResource(stickerResource)
        else -> null
    }
    if (stickerBitmap != null) {
        val bitmap = stickerBitmap
        val crop = element.crop.sanitized()
        Canvas(modifier.clipToBounds()) {
            val sourceLeft = (bitmap.width * crop.left).roundToInt().coerceIn(0, bitmap.width - 1)
            val sourceTop = (bitmap.height * crop.top).roundToInt().coerceIn(0, bitmap.height - 1)
            val sourceRight = (bitmap.width * crop.right).roundToInt().coerceIn(sourceLeft + 1, bitmap.width)
            val sourceBottom = (bitmap.height * crop.bottom).roundToInt().coerceIn(sourceTop + 1, bitmap.height)
            drawImage(
                image = bitmap,
                srcOffset = IntOffset(sourceLeft, sourceTop),
                srcSize = IntSize(sourceRight - sourceLeft, sourceBottom - sourceTop),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                // 默认 Low（双线性）在缩小时边缘锯齿明显，High 走高质量重采样
                filterQuality = androidx.compose.ui.graphics.FilterQuality.High
            )
        }
        return
    }

    val accent = Color(element.color)
    val contentColor = if (accent.luminance() > .55f) Color(0xFF202124) else Color.White
    when (element.style) {
        "circle" -> Surface(
            modifier = modifier,
            shape = CircleShape,
            color = accent,
            shadowElevation = 3.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(element.sticker, fontSize = fontSize.sp, color = contentColor)
            }
        }
        "card" -> Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.extraLarge,
            color = accent,
            shadowElevation = 3.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(element.sticker, fontSize = fontSize.sp, color = contentColor)
            }
        }
        "outline" -> Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.extraLarge,
            color = accent.copy(alpha = .08f),
            border = androidx.compose.foundation.BorderStroke(2.dp, accent),
            tonalElevation = 0.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(element.sticker, fontSize = fontSize.sp)
            }
        }
        else -> Box(modifier, contentAlignment = Alignment.Center) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(.58f).height(5.dp)
                    .background(accent, CircleShape)
            )
            Text(element.sticker, fontSize = fontSize.sp)
        }
    }
}

@Composable
private fun EditableTableElement(
    element: TableElement,
    tool: EditorTool,
    selected: Boolean,
    modifier: Modifier,
    onChange: (TableElement) -> Unit
) {
    val accent = Color(element.borderColor)
    // 表头底色与拖拽预览一致：边框色的 72% 透明版本，而不是不透明边框色
    val headerFill = accent.copy(alpha = .72f)
    // 文字颜色按“表头色叠加在白底上”的实际亮度判断
    val headerLuminance = accent.luminance() * .72f + .28f
    val headerTextColor = if (headerLuminance > .55f) Color(0xFF161616) else Color.White
    val bodyBackground = element.fillColor?.let(::Color) ?: Color.White
    Box(modifier.background(bodyBackground)) {
        val density = LocalDensity.current
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            for (row in 0 until element.rows) {
                androidx.compose.foundation.layout.Row(Modifier.weight(1f)) {
                    for (column in 0 until element.columns) {
                        val index = row * element.columns + column
                        val header = (element.headerRow && row == 0) || (element.headerColumn && column == 0)
                        BasicTextField(
                            value = element.cells.getOrElse(index) { "" },
                            onValueChange = { value ->
                                val cells = element.cells.toMutableList().apply {
                                    while (size < element.rows * element.columns) add("")
                                    this[index] = value
                                }
                                onChange(element.copy(cells = cells))
                            },
                            // 表格工具或选中态（变换套件可见）都允许输入
                            readOnly = !(tool == EditorTool.Table || selected),
                            modifier = Modifier.weight(1f).fillMaxSize()
                                .background(if (header) headerFill else Color.Transparent)
                                .border(element.borderWidth.dp, Color(element.borderColor)).padding(5.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = if (header) headerTextColor else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (header) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * 画布上的公式元素：原生 LaTeX 渲染（FormulaEngine），
 * 按元素框自适应等比缩放，点按打开公式编辑器。
 */
@Composable
private fun FormulaElementContent(
    element: FormulaElement,
    modifier: Modifier,
    onEdit: () -> Unit
) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = onEdit
        ),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 16)
        val color = Color(element.color)
        val errorColor = MaterialTheme.colorScheme.error
        val referenceSize = with(density) { FORMULA_REFERENCE_FONT_SP.sp.toPx() }
        val box = remember(element.latex, color, errorColor, referenceSize) {
            layoutFormula(measurer, density, element.latex, referenceSize, color, errorColor, display = true)
        }
        if (box == null || box.width <= 0f || box.height <= 0f) {
            Text(
                element.latex.ifBlank { "公式" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            return@BoxWithConstraints
        }
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        // 等比缩放到元素框内：变换套件拉伸框体时公式随之缩放，不裁剪不变形
        val fit = min(maxWidthPx / box.width, maxHeightPx / box.height) * .92f
        androidx.compose.foundation.Canvas(
            Modifier.size(
                with(density) { (box.width * fit).toDp() },
                with(density) { (box.height * fit).toDp() }
            )
        ) {
            withTransform({ scale(fit, fit, pivot = Offset.Zero) }) {
                box.render(this, 0f, box.ascent)
            }
        }
    }
}

/**
 * 画布上的图表元素：M2 起接入 [com.feng.suixinji.ui.plot.PlotEngine] 真正绘制
 * 坐标系 / 网格 / 系列 / 标记 / 刻度标签。
 *
 * 渲染流程：
 * 1. 解码 PlotElement.content → PlotContent
 * 2. Canvas onSizeChanged 拿到像素矩形
 * 3. PlotEngine.buildContext 计算尺度 + 刻度
 * 4. PlotEngine.render 在 DrawScope 上绘制
 *
 * 空图表（无 series）显示占位提示。点击元素触发 [onEdit] 打开编辑面板。
 */
@Composable
private fun PlotElementContent(
    element: PlotElement,
    modifier: Modifier,
    onEdit: () -> Unit = {},
) {
    val content = remember(element.content) {
        runCatching { com.feng.suixinji.ui.plot.decodePlotContent(element.content) }
            .getOrNull() ?: com.feng.suixinji.ui.plot.PlotContent()
    }
    Surface(
        modifier = modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = onEdit,
        ),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                val canvasRect = Rect(0f, 0f, size.width, size.height)
                val ctx = com.feng.suixinji.ui.plot.PlotEngine.buildContext(content, canvasRect)
                with(com.feng.suixinji.ui.plot.PlotEngine) {
                    render(content, ctx)
                }
            }
            // 空图表占位提示
            if (content.series.isEmpty()) {
                Text(
                    "空图表 · 点击编辑添加数据",
                    modifier = Modifier.align(Alignment.Center),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 公式排版的参考字号（sp）；画布元素与插入时的框体估算都以它为基准。 */
internal const val FORMULA_REFERENCE_FONT_SP = 22f

@Composable
private fun UnifiedImage(source: String, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, source) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val stream = if (source.startsWith("content://") || source.startsWith("file://")) {
                    context.contentResolver.openInputStream(android.net.Uri.parse(source))
                        ?: java.io.File(source.removePrefix("file://")).inputStream()
                } else URL(source).openConnection().apply { connectTimeout = 8_000; readTimeout = 8_000 }.getInputStream()
                stream.use(BitmapFactory::decodeStream)
            }.getOrNull()
        }
    }
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        bitmap?.let { Image(it.asImageBitmap(), "图片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun UnifiedImageCarousel(sources: List<String>, modifier: Modifier) {
    if (sources.isEmpty()) return
    HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { sources.size }, modifier = modifier,
        preferredItemWidth = 180.dp, itemSpacing = 8.dp
        // maskClip：跟随轮播项遮罩变形，两端小项呈 M3 胶囊造型
    ) { index -> UnifiedImage(sources[index], Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge)) }
}

private fun smoothClosed(points: List<UPoint>): List<UPoint> {
    if (points.size < 3) return points
    val sampled = points.filterIndexed { index, _ -> index % 2 == 0 }.toMutableList()
    if (sampled.first() != sampled.last()) sampled += sampled.first()
    return sampled
}

private fun pointInPolygon(x: Float, y: Float, polygon: List<UPoint>): Boolean {
    if (polygon.size < 3) return false
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val a = polygon[i]; val b = polygon[j]
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / ((b.y - a.y).takeIf { abs(it) > .0001f } ?: .0001f) + a.x) inside = !inside
        j = i
    }
    return inside
}
