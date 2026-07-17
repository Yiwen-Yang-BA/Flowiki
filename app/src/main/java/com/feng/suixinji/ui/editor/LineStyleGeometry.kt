package com.feng.suixinji.ui.editor

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 线型的纯几何计算。把点线、波浪线和箭头尖端从 Compose 绘制代码中拆开，
 * 这样编辑器画布与 AI 白板预览可以共享完全相同、可单元测试的结果。
 */
internal data class StyledLinePoint(val x: Float, val y: Float)

internal data class ArrowHeadGeometry(
    val first: StyledLinePoint,
    val second: StyledLinePoint,
)

internal object LineStyleGeometry {
    /**
     * 返回包含首尾端点的等距圆点中心。圆点半径由绘制层使用 strokeWidth / 2 决定，
     * 不依赖 dashPathEffect 的“极短线段”近似，因此缩放后仍然是圆点。
     */
    fun dottedCenters(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        strokeWidth: Float,
    ): List<StyledLinePoint> {
        val dx = endX - startX
        val dy = endY - startY
        val length = hypot(dx, dy)
        if (length < GEOMETRY_EPSILON) return listOf(StyledLinePoint(startX, startY))

        val preferredSpacing = max(7f, strokeWidth.coerceAtLeast(1f) * 2.35f)
        val intervalCount = max(1, (length / preferredSpacing).roundToInt())
        return (0..intervalCount).map { index ->
            val t = index.toFloat() / intervalCount
            StyledLinePoint(startX + dx * t, startY + dy * t)
        }
    }

    /**
     * 沿任意起终点方向生成正弦波。整数波周期配合首尾缓入缓出包络，保证波浪线
     * 精确落在端点，并使首尾切线回到箭头的轴向，不会让斜向箭头尖端“拐弯”。
     */
    fun wavyPoints(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        strokeWidth: Float,
    ): List<StyledLinePoint> {
        val dx = endX - startX
        val dy = endY - startY
        val length = hypot(dx, dy)
        if (length < GEOMETRY_EPSILON) return listOf(StyledLinePoint(startX, startY))

        val safeWidth = strokeWidth.coerceAtLeast(1f)
        val targetWavelength = max(18f, safeWidth * 5f)
        val cycleCount = max(1, (length / targetWavelength).roundToInt())
        val sampleCount = max(cycleCount * 14, ceil(length / 3f).toInt()).coerceIn(14, 512)
        val amplitude = min(max(3f, safeWidth * 1.2f), length * .16f)
        val normalX = -dy / length
        val normalY = dx / length

        val points = (0..sampleCount).mapTo(mutableListOf<StyledLinePoint>()) { index ->
            val t = index.toFloat() / sampleCount
            val envelope = sin(PI.toFloat() * t).let { it * it }
            val normalOffset = sin(2f * PI.toFloat() * cycleCount * t) * amplitude * envelope
            StyledLinePoint(
                x = startX + dx * t + normalX * normalOffset,
                y = startY + dy * t + normalY * normalOffset,
            )
        }
        // 避免三角函数浮点误差让端点差几个 ulp，连接和命中测试都需要精确端点。
        points[0] = StyledLinePoint(startX, startY)
        points[points.lastIndex] = StyledLinePoint(endX, endY)
        return points
    }

    /** 箭头尖端始终按真实起终点轴向计算，不受虚线节奏或波浪采样相位影响。 */
    fun arrowHead(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        strokeWidth: Float,
    ): ArrowHeadGeometry? {
        val dx = endX - startX
        val dy = endY - startY
        val length = hypot(dx, dy)
        if (length < GEOMETRY_EPSILON) return null

        val angle = atan2(dy, dx)
        val preferredLength = max(14f, strokeWidth.coerceAtLeast(1f) * 4.5f)
        val headLength = min(preferredLength, max(4f, length * .45f))
        val spread = Math.toRadians(28.0).toFloat()
        return ArrowHeadGeometry(
            first = StyledLinePoint(
                endX - cos(angle - spread) * headLength,
                endY - sin(angle - spread) * headLength,
            ),
            second = StyledLinePoint(
                endX - cos(angle + spread) * headLength,
                endY - sin(angle + spread) * headLength,
            ),
        )
    }

    private const val GEOMETRY_EPSILON = .001f
}
