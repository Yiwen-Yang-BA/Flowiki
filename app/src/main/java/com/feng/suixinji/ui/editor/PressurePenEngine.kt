package com.feng.suixinji.ui.editor

import android.graphics.Canvas
import android.graphics.Matrix
import android.util.Base64
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import androidx.ink.strokes.StrokeInputBatch
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import kotlin.math.roundToInt

const val PRESSURE_PEN_BRUSH_ID = "androidx_pressure_pen_v1"

data class CapturedPressureStroke(
    val frame: UFrame,
    val encodedInputs: String,
    val recognitionPoints: List<UPoint>,
    val color: Long,
    val size: Float,
    val opacity: Float,
    val epsilon: Float
)

/**
 * The official AndroidX Ink pressure pen adapter used by the unified scene graph.
 * Points remain in document coordinates; only the renderer receives screen-scaled points.
 */
object PressurePenEngine {
    private val renderer by lazy { CanvasStrokeRenderer.create() }
    private val identityMatrix = Matrix()

    fun createBrush(color: Long, size: Float, opacity: Float, epsilon: Float = .1f): Brush {
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        val argb = ((alpha shl 24) or (color and 0x00FF_FFFFL)).toInt()
        return Brush.createWithColorIntArgb(
            StockBrushes.pressurePen(), argb, size.coerceAtLeast(.2f),
            epsilon.coerceIn(.01f, size.coerceAtLeast(.2f))
        )
    }

    /** Converts an official finished Stroke to compact, local-coordinate storage. */
    fun capture(stroke: Stroke): CapturedPressureStroke? = runCatching {
        val inputs = stroke.inputs
        if (inputs.size < 2) return@runCatching null
        val points = List(inputs.size) { index ->
            val input = inputs[index]
            UPoint(
                x = input.x,
                y = input.y,
                pressure = if (input.hasPressure) input.pressure else -1f,
                time = input.elapsedTimeMillis,
                tilt = if (input.hasTilt) input.tiltRadians else -1f,
                orientation = if (input.hasOrientation) input.orientationRadians else -1f
            )
        }
        val left = points.minOf { it.x }
        val top = points.minOf { it.y }
        val argb = stroke.brush.colorIntArgb
        CapturedPressureStroke(
            frame = UFrame(
                left, top,
                (points.maxOf { it.x } - left).coerceAtLeast(4f),
                (points.maxOf { it.y } - top).coerceAtLeast(4f)
            ),
            // Preserve the exact finalized AndroidX Ink input batch. Rebuilding the
            // stroke in a translated coordinate space can change modeled geometry.
            encodedInputs = Base64.encodeToString(inputs.encode(), Base64.NO_WRAP),
            recognitionPoints = points,
            color = (0xFF000000L or (argb.toLong() and 0x00FF_FFFFL)),
            size = stroke.brush.size,
            opacity = ((argb ushr 24) and 0xFF) / 255f,
            epsilon = stroke.brush.epsilon
        )
    }.getOrNull()

    fun restore(encodedInputs: String, color: Long, size: Float, opacity: Float, epsilon: Float): Stroke? {
        if (encodedInputs.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(encodedInputs, Base64.DEFAULT)
            val inputs = StrokeInputBatch.decode(bytes)
            Stroke(createBrush(color, size, opacity, epsilon), inputs)
        }.getOrNull()
    }

    fun buildStroke(
        points: List<UPoint>,
        color: Long,
        size: Float,
        opacity: Float,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): Stroke? {
        if (points.size < 2 || scale <= 0f) return null
        return runCatching {
            val batch = MutableStrokeInputBatch()
            val firstTime = points.first().time
            val hasTilt = points.all { it.tilt >= 0f }
            val hasOrientation = points.all { it.orientation >= 0f }
            var lastElapsed = 0L
            var lastX = Float.NaN
            var lastY = Float.NaN
            var accepted = 0
            points.forEachIndexed { index, point ->
                val elapsed = if (point.time > 0L) {
                    (point.time - firstTime).coerceAtLeast(lastElapsed)
                } else {
                    index.toLong().coerceAtLeast(lastElapsed)
                }
                val x = (point.x + offsetX) * scale
                val y = (point.y + offsetY) * scale
                // Some stylus drivers repeat the current sample inside MotionEvent history.
                // AndroidX Ink rejects an identical position+timestamp pair.
                if (accepted > 0 && x == lastX && y == lastY && elapsed == lastElapsed) {
                    return@forEachIndexed
                }
                batch.add(
                    InputToolType.STYLUS, x, y, elapsed,
                    StrokeInput.NO_STROKE_UNIT_LENGTH,
                    point.pressure.takeIf { it >= 0f }?.coerceIn(0f, 1f) ?: StrokeInput.NO_PRESSURE,
                    if (hasTilt) point.tilt.coerceIn(0f, (Math.PI / 2.0).toFloat()) else StrokeInput.NO_TILT,
                    if (hasOrientation) point.orientation else StrokeInput.NO_ORIENTATION
                )
                lastElapsed = elapsed
                lastX = x
                lastY = y
                accepted++
            }
            if (accepted < 2) return@runCatching null
            val scaledSize = (size * scale).coerceAtLeast(.2f)
            val brush = createBrush(color, scaledSize, opacity, (scaledSize * .03f).coerceIn(.05f, scaledSize))
            Stroke(brush, batch)
        }.getOrNull()
    }

    fun draw(canvas: Canvas, stroke: Stroke) {
        renderer.draw(canvas, stroke, identityMatrix)
    }

    /**
     * CanvasStrokeRenderer.draw never applies the matrix argument to the canvas —
     * per its contract the matrix is only a rendering-quality hint (anti-aliasing,
     * texture level of detail). Positioning is the caller's job, so the same
     * transform must be concatenated onto the canvas before drawing.
     */
    private fun drawTransformed(canvas: Canvas, stroke: Stroke, transform: Matrix) {
        val checkpoint = canvas.save()
        try {
            canvas.concat(transform)
            renderer.draw(canvas, stroke, transform)
        } finally {
            canvas.restoreToCount(checkpoint)
        }
    }

    fun draw(canvas: Canvas, stroke: Stroke, scale: Float, offsetX: Float, offsetY: Float) {
        // Element-local stroke inputs: screen = (input + elementOffset) * documentScale.
        val transform = Matrix().apply {
            setScale(scale, scale)
            postTranslate(offsetX * scale, offsetY * scale)
        }
        drawTransformed(canvas, stroke, transform)
    }

    /** Renders an untouched page-coordinate Stroke through an element transform. */
    fun drawPageStroke(
        canvas: Canvas,
        stroke: Stroke,
        pageScale: Float,
        frame: UFrame,
        inputBounds: UFrame
    ) {
        val sx = frame.width / inputBounds.width.coerceAtLeast(.001f)
        val sy = frame.height / inputBounds.height.coerceAtLeast(.001f)
        val transform = Matrix().apply {
            setScale(pageScale * sx, pageScale * sy)
            postTranslate(
                pageScale * (frame.left - inputBounds.left * sx),
                pageScale * (frame.top - inputBounds.top * sy)
            )
        }
        drawTransformed(canvas, stroke, transform)
    }
}
