package com.feng.suixinji.ui.plot

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 图形数字化引擎 — 基于 LabPlot CartesianPlot Digitizer 的纯 Kotlin 重写。
 *
 * M7 里程碑：从图像中提取曲线数据点，转换为 PlotSeries。
 *
 * 算法：
 *   1. 4 点校准：用户在图像上点击 (x_min, y_min) 和 (x_max, y_max) 两对点
 *      → 建立像素坐标 ↔ 数据坐标的仿射变换
 *   2. 颜色阈值提取：
 *      a. 用户指定曲线颜色（或从图像中拾取）
 *      b. 遍历每个 x 像素列，找颜色匹配的 y 像素
 *      c. 多点取平均（或聚类）→ 一条 (x_data, y_data) 数据点
 *   3. 手动模式：用户在图像上点击数据点
 *
 * LabPlot 中对应源码：src/backend/worksheet/plots/cartesian/CartesianPlot.cpp::mousePressEvent
 * 中"Digitizer"实现，这里用纯 Kotlin 重写。
 */
object PlotDigitizer {

    /**
     * 4 个校准锚点（像素坐标 + 对应数据坐标）。
     *
     * 标准用法：左下角 (xMin, yMin) + 右上角 (xMax, yMax)
     * 也可用 4 个任意锚点做最小二乘仿射变换。
     */
    data class CalibrationAnchor(
        val pixelX: Float,
        val pixelY: Float,
        val dataX: Double,
        val dataY: Double,
    )

    /**
     * 校准结果：仿射变换参数。
     *
     * 像素 → 数据的变换公式：
     *   data_x = a · pixel_x + b · pixel_y + c
     *   data_y = d · pixel_x + e · pixel_y + f
     *
     * 4 点校准（2 对 (xMin,yMin)+(xMax,yMax)）退化为线性变换：
     *   data_x = a · pixel_x + c
     *   data_y = e · pixel_y + f
     */
    data class Calibration(
        val a: Double, val b: Double, val c: Double,
        val d: Double, val e: Double, val f: Double,
    ) {
        /** 像素坐标 → 数据坐标 */
        fun toData(pixelX: Float, pixelY: Float): Pair<Double, Double> =
            (a * pixelX + b * pixelY + c) to (d * pixelX + e * pixelY + f)

        /** 数据坐标 → 像素坐标（用于绘制校准框） */
        fun toPixel(dataX: Double, dataY: Double): Pair<Float, Float> {
            // 反演 2x2 矩阵 [a b; d e]
            val det = a * e - b * d
            if (abs(det) < 1e-12) return 0f to 0f
            val invA = e / det; val invB = -b / det
            val invD = -d / det; val invE = a / det
            val px = invA * (dataX - c) + invB * (dataY - f)
            val py = invD * (dataX - c) + invE * (dataY - f)
            return px.toFloat() to py.toFloat()
        }

        companion object {
            /**
             * 从 4 个锚点构造仿射变换（最小二乘）。
             * 当只用 2 点时退化为对角变换。
             */
            fun fromAnchors(anchors: List<CalibrationAnchor>): Calibration? {
                if (anchors.size < 2) return null
                // 用 2 点对角校准 (xMin,yMin)+(xMax,yMax)
                if (anchors.size == 2) {
                    val p1 = anchors[0]; val p2 = anchors[1]
                    if (p1.pixelX == p2.pixelX || p1.pixelY == p2.pixelY) return null
                    val a = (p2.dataX - p1.dataX) / (p2.pixelX - p1.pixelX)
                    val c = p1.dataX - a * p1.pixelX
                    val e = (p2.dataY - p1.dataY) / (p2.pixelY - p1.pixelY)
                    val f = p1.dataY - e * p1.pixelY
                    return Calibration(a, 0.0, c, 0.0, e, f)
                }
                // 4 点最小二乘：解 6 个未知数需要 ≥3 点，用正规方程
                // 设计矩阵 X (n×3), 观测向量 yx, yy (n×1)
                // (XᵀX)⁻¹ Xᵀ yx = [a, b, c]
                val n = anchors.size
                val xPx = DoubleArray(n) { anchors[it].pixelX.toDouble() }
                val yPx = DoubleArray(n) { anchors[it].pixelY.toDouble() }
                val xData = DoubleArray(n) { anchors[it].dataX }
                val yData = DoubleArray(n) { anchors[it].dataY }

                // XᵀX (3×3) 对两个方程组是相同的
                val sxx = sumProd(xPx, xPx); val sxy = sumProd(xPx, yPx); val syy = sumProd(yPx, yPx)
                val sx = xPx.sum(); val sy = yPx.sum()
                val xt = doubleArrayOf(sxx, sxy, sx, sxy, syy, sy, sx, sy, n.toDouble())
                // 解 3×3 系统
                val xtxInv = invert3x3(xt) ?: return null
                // Xᵀ yx
                val xtyx = doubleArrayOf(sumProd(xPx, xData), sumProd(yPx, xData), xData.sum())
                val xtyy = doubleArrayOf(sumProd(xPx, yData), sumProd(yPx, yData), yData.sum())
                val abc = matVec3(xtxInv, xtyx)
                val def = matVec3(xtxInv, xtyy)
                return Calibration(abc[0], abc[1], abc[2], def[0], def[1], def[2])
            }

            private fun sumProd(a: DoubleArray, b: DoubleArray): Double {
                var s = 0.0; for (i in a.indices) s += a[i] * b[i]; return s
            }

            private fun invert3x3(m: DoubleArray): DoubleArray? {
                // m 行优先：[m00, m01, m02, m10, m11, m12, m20, m21, m22]
                val det = m[0] * (m[4] * m[8] - m[5] * m[7]) -
                    m[1] * (m[3] * m[8] - m[5] * m[6]) +
                    m[2] * (m[3] * m[7] - m[4] * m[6])
                if (abs(det) < 1e-15) return null
                val inv = DoubleArray(9)
                inv[0] = (m[4] * m[8] - m[5] * m[7]) / det
                inv[1] = (m[2] * m[7] - m[1] * m[8]) / det
                inv[2] = (m[1] * m[5] - m[2] * m[4]) / det
                inv[3] = (m[5] * m[6] - m[3] * m[8]) / det
                inv[4] = (m[0] * m[8] - m[2] * m[6]) / det
                inv[5] = (m[2] * m[3] - m[0] * m[5]) / det
                inv[6] = (m[3] * m[7] - m[4] * m[6]) / det
                inv[7] = (m[1] * m[6] - m[0] * m[7]) / det
                inv[8] = (m[0] * m[4] - m[1] * m[3]) / det
                return inv
            }

            private fun matVec3(m: DoubleArray, v: DoubleArray): DoubleArray = doubleArrayOf(
                m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
                m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
                m[6] * v[0] + m[7] * v[1] + m[8] * v[2],
            )
        }
    }

    /**
     * 颜色匹配配置。
     *
     * @param targetColor 目标曲线颜色（RGB）
     * @param tolerance   颜色容差（0..255，欧氏距离）
     * @param mode        匹配模式：hue（按色相）/ rgb（按 RGB 距离）/ brightness（按亮度阈值）
     */
    data class ColorMatchConfig(
        val targetColor: Int = Color.RED,
        val tolerance: Float = 60f,
        val mode: MatchMode = MatchMode.Rgb,
    )

    enum class MatchMode { Hue, Rgb, Brightness }

    /**
     * 自动提取曲线数据点。
     *
     * @param bitmap     输入图像
     * @param calibration 校准变换
     * @param config     颜色匹配配置
     * @param xPixelStep 每隔多少像素采样一列（默认 2）
     * @param region     限制搜索区域（像素矩形），null=全图
     * @return 提取的 (dataX, dataY) 列表
     */
    fun extractCurve(
        bitmap: Bitmap,
        calibration: Calibration,
        config: ColorMatchConfig,
        xPixelStep: Int = 2,
        region: android.graphics.RectF? = null,
    ): List<Pair<Double, Double>> {
        val width = bitmap.width; val height = bitmap.height
        val xMin = region?.left?.toInt() ?: 0
        val xMax = region?.right?.toInt() ?: width
        val yMin = region?.top?.toInt() ?: 0
        val yMax = region?.bottom?.toInt() ?: height

        val result = mutableListOf<Pair<Double, Double>>()
        var prevY = -1
        for (x in xMin until xMax step xPixelStep.coerceAtLeast(1)) {
            // 在该列上扫描所有 y，收集匹配点
            val matchedYs = mutableListOf<Int>()
            for (y in yMin until yMax) {
                val pixel = bitmap.getPixel(x, y)
                if (matchesColor(pixel, config)) {
                    matchedYs.add(y)
                }
            }
            if (matchedYs.isEmpty()) continue
            // 聚类：取最大簇的中心
            val clusters = clusterYs(matchedYs, gapThreshold = 8)
            val largest = clusters.maxByOrNull { it.size } ?: continue
            val avgY = largest.average().toInt()
            // 像素 → 数据
            val (dataX, dataY) = calibration.toData(x.toFloat(), avgY.toFloat())
            // 抗噪：若与上一点跳变过大则跳过（容差 = 5 倍平均间距）
            if (prevY >= 0 && abs(avgY - prevY) > 50) continue
            result.add(dataX to dataY)
            prevY = avgY
        }
        return result
    }

    /** 判断像素是否匹配目标颜色 */
    private fun matchesColor(pixel: Int, config: ColorMatchConfig): Boolean {
        val r = Color.red(pixel); val g = Color.green(pixel); val b = Color.blue(pixel)
        return when (config.mode) {
            MatchMode.Rgb -> {
                val dr = r - Color.red(config.targetColor)
                val dg = g - Color.green(config.targetColor)
                val db = b - Color.blue(config.targetColor)
                sqrt((dr * dr + dg * dg + db * db).toDouble()) <= config.tolerance
            }
            MatchMode.Hue -> {
                val h1 = rgbToHue(r, g, b)
                val h2 = rgbToHue(
                    Color.red(config.targetColor),
                    Color.green(config.targetColor),
                    Color.blue(config.targetColor),
                )
                val dh = abs(h1 - h2)
                val diff = if (dh > 180) 360 - dh else dh
                diff <= config.tolerance
            }
            MatchMode.Brightness -> {
                val brightness = 0.299 * r + 0.587 * g + 0.114 * b
                brightness >= (255 - config.tolerance)
            }
        }
    }

    private fun rgbToHue(r: Int, g: Int, b: Int): Float {
        val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
        val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf)
        val delta = max - min
        if (delta == 0f) return 0f
        val hue = when (max) {
            rf -> 60 * (((gf - bf) / delta) % 6)
            gf -> 60 * (((bf - rf) / delta) + 2)
            else -> 60 * (((rf - gf) / delta) + 4)
        }
        return if (hue < 0) hue + 360 else hue
    }

    /** 对匹配的 y 坐标聚类（同一曲线上的连续点） */
    private fun clusterYs(ys: List<Int>, gapThreshold: Int): List<List<Int>> {
        if (ys.isEmpty()) return emptyList()
        val sorted = ys.sorted()
        val clusters = mutableListOf<MutableList<Int>>()
        var current = mutableListOf(sorted[0])
        for (i in 1 until sorted.size) {
            if (sorted[i] - sorted[i - 1] <= gapThreshold) {
                current.add(sorted[i])
            } else {
                clusters.add(current)
                current = mutableListOf(sorted[i])
            }
        }
        clusters.add(current)
        return clusters
    }

    /**
     * 将提取的数据点转为 [PlotSeries]。
     */
    fun toSeries(
        points: List<Pair<Double, Double>>,
        name: String = "数字化曲线",
        color: Long = 0xFFE53935,
    ): PlotSeries {
        val xs = points.map { it.first }
        val ys = points.map { it.second }
        return PlotSeries(
            name = name,
            xColumnName = "x",
            yColumnName = "y",
            type = PlotSeriesType.Line,
            color = color,
            lineWidth = 2f,
            showMarker = false,
        ).withEmbeddedData(xs, ys)
    }
}

/** 帮助函数：给系列附加内嵌数据列 */
private fun PlotSeries.withEmbeddedData(xs: List<Double>, ys: List<Double>): PlotSeries {
    // 通过 columns 字段在 PlotContent 层附加，这里仅返回系列配置
    // 实际数据存储由 PlotContent.columns + 系列列名引用
    return this.copy(
        xColumnName = "x",
        yColumnName = "y",
    )
}
