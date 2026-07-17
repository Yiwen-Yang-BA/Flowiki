package com.feng.suixinji.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val DRAW_DURATION_MS = 460L
private const val STAGGER_MS = 150L

/**
 * 只读白板场景渲染器：把白板 agent 画出的元素按比例缩放到卡片内，并以"一笔一笔画出来"的动画
 * 逐个揭示——线条/箭头/手绘笔迹沿路径描出，矩形/椭圆/文字/便签则从左到右擦入；多个元素错峰登场，
 * 于是你能看到实时的作图过程，而不是所有图形瞬间弹出。
 *
 * 形状复用编辑器画布的绘制原语 [drawDimensionalShape]，因此预览与真正落到笔记后的效果一致。
 */
@Composable
fun WhiteboardScenePreview(
    elements: List<CanvasElement>,
    modifier: Modifier = Modifier,
    maxHeight: androidx.compose.ui.unit.Dp = 340.dp,
    animate: Boolean = true,
) {
    if (elements.isEmpty()) return
    val bounds = contentBounds(elements) ?: return
    val density = LocalDensity.current
    val context = LocalContext.current

    // Studio 的内联白板同样要显示真实内置贴纸；不能只在打开到编辑器后才出现。
    // AI 协议只允许 StickerCatalog 中的应用私有 drawable，因此这里不会下载或执行外部内容。
    val stickerKeys = elements.filterIsInstance<StickerElement>().map { it.sticker }.distinct()
    val stickerBitmaps: Map<String, ImageBitmap> = remember(context, stickerKeys) {
        stickerKeys.mapNotNull { source ->
            val bitmap = if (source.startsWith("/")) {
                android.graphics.BitmapFactory.decodeFile(source)
            } else {
                val resourceId = context.resources.getIdentifier(source, "drawable", context.packageName)
                resourceId.takeIf { it != 0 }?.let { android.graphics.BitmapFactory.decodeResource(context.resources, it) }
            }
            bitmap?.asImageBitmap()?.let { source to it }
        }.toMap()
    }

    // 公式元素在组合期预排版（TextMeasurer 仅组合期可得），绘制阶段直接画 MathBox
    val formulaMeasurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 16)
    val formulaErrorColor = androidx.compose.material3.MaterialTheme.colorScheme.error
    val formulaReferencePx = with(density) { FORMULA_REFERENCE_FONT_SP.sp.toPx() }
    val formulaBoxes: Map<String, MathBox> = remember(elements, formulaReferencePx, formulaErrorColor) {
        elements.filterIsInstance<FormulaElement>().mapNotNull { element ->
            layoutFormula(
                formulaMeasurer, density, element.latex, formulaReferencePx,
                Color(element.color), formulaErrorColor, display = true,
            )?.let { element.id to it }
        }.toMap()
    }

    // 动画状态：用 rememberSaveable 保存"已完成"标志，避免 LazyColumn 滑出再回来时
    // remember 被回收导致 startAt 清空、clock 归零、画布变空白。
    // 一旦动画播放完毕就永久标记为完成，二次进入直接显示完整内容。
    var animationCompleted by rememberSaveable { mutableStateOf(false) }
    val startAt = remember { HashMap<String, Long>() }
    var clock by remember { mutableLongStateOf(0L) }
    val ids = elements.map { it.id }

    LaunchedEffect(ids, animate, animationCompleted) {
        if (!animate || animationCompleted) return@LaunchedEffect
        while (true) {
            val frame = withFrameMillis { it }
            var lastStart = startAt.values.maxOrNull() ?: (frame - STAGGER_MS)
            elements.sortedBy { it.zIndex }.forEach { element ->
                if (startAt[element.id] == null) {
                    lastStart = maxOf(frame, lastStart + STAGGER_MS)
                    startAt[element.id] = lastStart
                }
            }
            clock = frame
            val allDone = elements.all { element ->
                val start = startAt[element.id] ?: frame
                frame - start >= DRAW_DURATION_MS
            }
            if (allDone) {
                animationCompleted = true
                break
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val availWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val contentW = bounds.width.coerceAtLeast(1f)
        val contentH = bounds.height.coerceAtLeast(1f)
        val scale = minOf(availWidthPx / contentW, maxHeightPx / contentH)
        val canvasWidthDp = with(density) { (contentW * scale).toDp() }
        val canvasHeightDp = with(density) { (contentH * scale).toDp() }

        Canvas(
            Modifier
                .align(Alignment.Center)
                .width(canvasWidthDp)
                .height(canvasHeightDp),
        ) {
            elements.sortedBy { it.zIndex }.forEach { element ->
                // 动画已完成、或 animate 关闭、或 clock 还没启动（LaunchedEffect 第一帧前），
                // 都直接按 progress=1 渲染完整内容，避免滑动回来时闪空白。
                val progress = if (!animate || animationCompleted || clock == 0L) {
                    1f
                } else {
                    val start = startAt[element.id]
                    if (start == null) 1f
                    else ((clock - start).toFloat() / DRAW_DURATION_MS).coerceIn(0f, 1f)
                }
                drawSceneElement(
                    element, bounds.left, bounds.top, scale, progress, formulaBoxes, stickerBitmaps,
                )
            }
        }
    }
}

private data class SceneBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

private fun contentBounds(elements: List<CanvasElement>): SceneBounds? {
    val frames = elements.map { it.frame }
    if (frames.isEmpty()) return null
    val pad = 24f
    val left = frames.minOf { it.left } - pad
    val top = frames.minOf { it.top } - pad
    val right = frames.maxOf { it.right } + pad
    val bottom = frames.maxOf { it.bottom } + pad
    return SceneBounds(left, top, right, bottom)
}

private fun DrawScope.drawSceneElement(
    element: CanvasElement,
    originX: Float,
    originY: Float,
    scale: Float,
    progress: Float,
    formulaBoxes: Map<String, MathBox> = emptyMap(),
    stickerBitmaps: Map<String, ImageBitmap> = emptyMap(),
) {
    if (progress <= 0f) return
    fun sx(x: Float) = (x - originX) * scale
    fun sy(y: Float) = (y - originY) * scale

    when (element) {
        is ShapeElement -> {
            val topLeft = Offset(sx(element.frame.left), sy(element.frame.top))
            val size = Size(element.frame.width * scale, element.frame.height * scale)
            val strokeWidth = (element.strokeWidth * scale).coerceAtLeast(1.5f)
            if (element.shape == "line" || element.shape == "arrow") {
                // 线条/箭头：沿走向把笔尖从起点推进到终点，箭头随笔尖前移
                val start = Offset(
                    sx(element.startX ?: element.frame.left),
                    sy(element.startY ?: element.frame.top),
                )
                val end = Offset(
                    sx(element.endX ?: element.frame.right),
                    sy(element.endY ?: element.frame.bottom),
                )
                val tip = Offset(
                    start.x + (end.x - start.x) * progress,
                    start.y + (end.y - start.y) * progress,
                )
                drawDimensionalShape(
                    shape = element.shape,
                    topLeft = topLeft,
                    size = size,
                    start = start,
                    end = tip,
                    color = Color(element.strokeColor),
                    width = strokeWidth,
                    lineStyle = element.lineStyle,
                    dimension = element.dimension,
                )
            } else {
                clipReveal(topLeft, size, progress) {
                    element.fillColor?.let { drawRect(Color(it), topLeft, size) }
                    drawDimensionalShape(
                        shape = element.shape,
                        topLeft = topLeft,
                        size = size,
                        start = topLeft,
                        end = topLeft + Offset(size.width, size.height),
                        color = Color(element.strokeColor),
                        width = strokeWidth,
                        lineStyle = element.lineStyle,
                        dimension = element.dimension,
                    )
                }
            }
        }

        is InkElement -> {
            val width = (element.strokeWidth * scale).coerceAtLeast(1.5f)
            val baseColor = Color(element.color)
            val inkColor = baseColor.copy(alpha = (baseColor.alpha * element.opacity).coerceIn(0f, 1f))
            element.strokes.forEach { stroke ->
                if (stroke.size > 1) {
                    val points = stroke.map { Offset(sx(element.frame.left + it.x), sy(element.frame.top + it.y)) }
                    drawTracedPolyline(points, inkColor, width, progress)
                }
            }
        }

        is StickerElement -> {
            val bitmap = stickerBitmaps[element.sticker] ?: return
            val topLeft = Offset(sx(element.frame.left), sy(element.frame.top))
            val size = Size(element.frame.width * scale, element.frame.height * scale)
            clipReveal(topLeft, size, progress) {
                withTransform({
                    rotate(element.rotation, pivot = topLeft + Offset(size.width / 2f, size.height / 2f))
                }) {
                    drawImage(
                        image = bitmap,
                        dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
                        dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                        filterQuality = FilterQuality.High,
                    )
                }
            }
        }

        is StickyNoteElement -> {
            val topLeft = Offset(sx(element.frame.left), sy(element.frame.top))
            val size = Size(element.frame.width * scale, element.frame.height * scale)
            clipReveal(topLeft, size, progress) {
                drawRoundRect(
                    color = Color(element.color),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * scale),
                )
                drawSceneText(
                    text = element.text,
                    left = topLeft.x + 8f * scale,
                    top = topLeft.y + 6f * scale,
                    fontSizePx = (16f * scale).coerceIn(9f, 40f),
                    colorArgb = 0xFF3A2E00.toInt(),
                    maxWidthPx = size.width - 16f * scale,
                )
            }
        }

        is TextElement -> {
            val topLeft = Offset(sx(element.frame.left), sy(element.frame.top))
            val size = Size(element.frame.width * scale, element.frame.height * scale)
            clipReveal(topLeft, size, progress) {
                drawSceneText(
                    text = element.text,
                    left = topLeft.x,
                    top = topLeft.y,
                    fontSizePx = (element.style.fontSize * scale).coerceIn(9f, 48f),
                    colorArgb = element.style.color.toInt(),
                    maxWidthPx = Float.MAX_VALUE,
                    fontFamily = element.style.fontFamily,
                    bold = element.style.bold,
                    italic = element.style.italic,
                    underline = element.style.underline,
                )
            }
        }

        is FormulaElement -> {
            val box = formulaBoxes[element.id] ?: return
            if (box.width <= 0f || box.height <= 0f) return
            val topLeft = Offset(sx(element.frame.left), sy(element.frame.top))
            val size = Size(element.frame.width * scale, element.frame.height * scale)
            clipReveal(topLeft, size, progress) {
                // 等比缩放进元素框并居中，与编辑器画布 FormulaElementContent 的口径一致
                val fit = minOf(size.width / box.width, size.height / box.height)
                withTransform({
                    translate(
                        topLeft.x + (size.width - box.width * fit) / 2f,
                        topLeft.y + (size.height - box.height * fit) / 2f,
                    )
                    scale(fit, fit, pivot = Offset.Zero)
                }) {
                    box.render(this, 0f, box.ascent)
                }
            }
        }

        else -> Unit
    }
}

/** 从左到右擦入揭示：进度未满时把绘制裁剪到左侧一条逐渐变宽的区域。 */
private inline fun DrawScope.clipReveal(
    topLeft: Offset,
    size: Size,
    progress: Float,
    block: DrawScope.() -> Unit,
) {
    if (progress >= 1f) {
        block()
        return
    }
    val revealWidth = (size.width * progress).coerceAtLeast(0.5f)
    clipRect(
        left = topLeft.x - 1f,
        top = topLeft.y - 1f,
        right = topLeft.x + revealWidth,
        bottom = topLeft.y + size.height + 1f,
    ) { block() }
}

/** 沿折线把笔迹按进度描出（用 PathMeasure 取前 progress 段）。 */
private fun DrawScope.drawTracedPolyline(
    points: List<Offset>,
    color: Color,
    width: Float,
    progress: Float,
) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (index in 1 until points.size) lineTo(points[index].x, points[index].y)
    }
    val stroke = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (progress >= 1f) {
        drawPath(path, color, style = stroke)
        return
    }
    val measure = android.graphics.PathMeasure(path.asAndroidPath(), false)
    val length = measure.length
    if (length <= 0f) return
    val revealed = android.graphics.Path()
    measure.getSegment(0f, length * progress, revealed, true)
    drawPath(revealed.asComposePath(), color, style = stroke)
}

/** 用底层 Android canvas 画文字（多行，顶部对齐）。 */
private fun DrawScope.drawSceneText(
    text: String,
    left: Float,
    top: Float,
    fontSizePx: Float,
    colorArgb: Int,
    maxWidthPx: Float,
    fontFamily: String = TEXT_FONT_SYSTEM,
    bold: Boolean = false,
    italic: Boolean = false,
    underline: Boolean = false,
) {
    if (text.isBlank()) return
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb
        textSize = fontSizePx
        typeface = androidTextTypeface(fontFamily, bold, italic)
        isUnderlineText = underline
    }
    drawContext.canvas.nativeCanvas.let { canvas ->
        if (maxWidthPx.isFinite()) {
            // StaticLayout performs real soft wrapping instead of replacing every
            // over-wide sticky-note line with an ellipsis. It respects explicit
            // newlines, CJK line-break opportunities and long Latin words.
            val layoutWidth = maxWidthPx.toInt().coerceAtLeast(1)
            val layout = android.text.StaticLayout.Builder
                .obtain(text, 0, text.length, paint, layoutWidth)
                .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(fontSizePx * .15f, 1f)
                .setMaxLines(Int.MAX_VALUE)
                .build()
            canvas.save()
            canvas.translate(left, top)
            layout.draw(canvas)
            canvas.restore()
        } else {
            val lineHeight = fontSizePx * 1.35f
            var baseline = top + fontSizePx
            text.split('\n').forEach { line ->
                canvas.drawText(line, left, baseline, paint)
                baseline += lineHeight
            }
        }
    }
}
