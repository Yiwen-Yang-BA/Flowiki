package com.feng.suixinji.ui.plot

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 数据约简算法库 — 基于 LabPlot NSL (nsl_geom_linesim) 的纯 Kotlin 重写。
 *
 * 算法附录 §3.6 几何简化：
 *   - Douglas-Peucker：递归保留偏离基线最远的点
 *   - Visvalingam-Whyatt：按有效三角形面积迭代删除最小面积点
 *   - Nth Point：每 n 个点保留一个
 *   - Reumann-Witkam：基于法向距离的线性简化
 */
object PlotReduce {

    /**
     * Douglas-Peucker 算法。
     *
     * @param points    输入点序列
     * @param tolerance 容差（点到线段的垂直距离阈值）
     * @return 简化后的点序列
     */
    fun douglasPeucker(points: List<Pair<Double, Double>>, tolerance: Double): List<Pair<Double, Double>> {
        if (points.size <= 2 || tolerance <= 0.0) return points
        val keep = BooleanArray(points.size)
        keep[0] = true; keep[points.size - 1] = true
        dpRecurse(points, 0, points.size - 1, tolerance, keep)
        return points.filterIndexed { i, _ -> keep[i] }
    }

    private fun dpRecurse(
        points: List<Pair<Double, Double>>,
        start: Int,
        end: Int,
        tolerance: Double,
        keep: BooleanArray,
    ) {
        if (end - start < 2) return
        var maxDist = 0.0
        var maxIdx = start
        val (x0, y0) = points[start]
        val (x1, y1) = points[end]
        for (i in start + 1 until end) {
            val (x, y) = points[i]
            val d = perpendicularDistance(x, y, x0, y0, x1, y1)
            if (d > maxDist) { maxDist = d; maxIdx = i }
        }
        if (maxDist > tolerance) {
            keep[maxIdx] = true
            dpRecurse(points, start, maxIdx, tolerance, keep)
            dpRecurse(points, maxIdx, end, tolerance, keep)
        }
    }

    /** 点到线段 (x0,y0)-(x1,y1) 的垂直距离 */
    private fun perpendicularDistance(
        x: Double, y: Double, x0: Double, y0: Double, x1: Double, y1: Double,
    ): Double {
        val dx = x1 - x0; val dy = y1 - y0
        val lenSq = dx * dx + dy * dy
        if (lenSq == 0.0) return hypot(x - x0, y - y0)
        val t = ((x - x0) * dx + (y - y0) * dy) / lenSq
        val tClamped = t.coerceIn(0.0, 1.0)
        val px = x0 + tClamped * dx
        val py = y0 + tClamped * dy
        return hypot(x - px, y - py)
    }

    /**
     * Visvalingam-Whyatt 算法：按三角形有效面积迭代删除。
     *
     * @param points          输入点序列
     * @param targetPointCount 目标点数（达到即停）
     * @return 简化后的点序列
     */
    fun visvalingamWhyatt(points: List<Pair<Double, Double>>, targetPointCount: Int): List<Pair<Double, Double>> {
        if (points.size <= targetPointCount || targetPointCount < 2) return points
        val mutable = points.toMutableList()
        while (mutable.size > targetPointCount) {
            // 找最小有效三角形面积的点
            var minArea = Double.MAX_VALUE
            var minIdx = -1
            for (i in 1 until mutable.size - 1) {
                val area = triangleArea(mutable[i - 1], mutable[i], mutable[i + 1])
                if (area < minArea) { minArea = area; minIdx = i }
            }
            if (minIdx > 0) mutable.removeAt(minIdx) else break
        }
        return mutable
    }

    private fun triangleArea(a: Pair<Double, Double>, b: Pair<Double, Double>, c: Pair<Double, Double>): Double {
        val (x1, y1) = a; val (x2, y2) = b; val (x3, y3) = c
        return abs((x2 - x1) * (y3 - y1) - (x3 - x1) * (y2 - y1)) / 2.0
    }

    /**
     * Nth Point 算法：每 n 个点保留第一个。
     *
     * @param points 输入点序列
     * @param step   采样步长（每 step 个点保留 1 个）
     * @return 简化后的点序列
     */
    fun nthPoint(points: List<Pair<Double, Double>>, step: Int): List<Pair<Double, Double>> {
        if (step <= 1 || points.size <= 2) return points
        val result = mutableListOf(points[0])
        var i = step
        while (i < points.size - 1) {
            result.add(points[i])
            i += step
        }
        result.add(points.last())
        return result
    }

    /**
     * Reumann-Witkam 算法：基于法向距离的线性简化。
     *
     * 算法：以最近保留的两点构造基线，若后续点偏离基线 < tolerance 则跳过，
     * 否则保留该点并以其作为新基线起点。
     *
     * @param points    输入点序列
     * @param tolerance 法向距离容差
     * @return 简化后的点序列
     */
    fun reumannWitkam(points: List<Pair<Double, Double>>, tolerance: Double): List<Pair<Double, Double>> {
        if (points.size <= 2 || tolerance <= 0.0) return points
        val result = mutableListOf(points[0], points[1])
        var baseStart = 0
        var baseEnd = 1
        for (i in 2 until points.size) {
            val (x0, y0) = points[baseStart]
            val (x1, y1) = points[baseEnd]
            val (x, y) = points[i]
            val d = perpendicularDistance(x, y, x0, y0, x1, y1)
            if (d > tolerance) {
                result.add(points[i])
                baseStart = baseEnd
                baseEnd = i
            }
        }
        // 确保末点保留
        if (result.last() != points.last()) result.add(points.last())
        return result
    }

    /**
     * 通用约简分发器。
     *
     * @param method          douglas_peucker / visvalingam_whyatt / nthpoint / reumann_witkam
     * @param tolerance       距离容差（DP 和 RW 用）
     * @param targetPointCount 目标点数（VW 用；0 表示自动按 tolerance 估算）
     */
    fun compute(
        points: List<Pair<Double, Double>>,
        method: String,
        tolerance: Double,
        targetPointCount: Int,
    ): List<Pair<Double, Double>> = when (method) {
        "douglas_peucker" -> douglasPeucker(points, tolerance)
        "visvalingam_whyatt" -> {
            val target = if (targetPointCount > 0) targetPointCount
                else max(2, (points.size * (1.0 - tolerance.coerceIn(0.0, 1.0))).toInt())
            visvalingamWhyatt(points, target)
        }
        "nthpoint" -> {
            val step = if (targetPointCount > 0) max(1, points.size / targetPointCount)
                else max(2, (1.0 + tolerance * 10).toInt())
            nthPoint(points, step)
        }
        "reumann_witkam" -> reumannWitkam(points, tolerance)
        else -> douglasPeucker(points, tolerance)
    }
}
