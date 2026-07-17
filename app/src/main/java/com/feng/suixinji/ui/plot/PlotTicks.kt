package com.feng.suixinji.ui.plot

import kotlin.math.E
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * 坐标轴刻度生成 — 纯 Kotlin 移植自 LabPlot Axis.cpp 的 nice numbers 算法。
 *
 * 核心算法（calculateAutoParameters）：
 *   主刻度间距恒为 D = A × 10^B，B 为整数，A ∈ {1, 2, 5}
 *   在三个候选间距 {d1, d2, d5} 中选择使 |候选总跨度 - 实际跨度| 最小者。
 *
 * 各尺度的刻度位置生成（retransformTicks 主循环）：
 *   Linear/Inverse : pos = start + inc * i
 *   Log10          : pos = start * 10^(inc * i)
 *   Log2           : pos = start * 2^(inc * i)
 *   Ln             : pos = start * e^(inc * i)
 *   Sqrt           : pos = (sqrt(start) + inc * i)^2
 */
object PlotTicks {

    /** 硬上限 — LabPlot maxNumberMajorTicks = 100 */
    const val MAX_MAJOR_TICKS = 100

    /**
     * 自动计算主刻度位置。
     *
     * @param scale    坐标尺度
     * @param start    逻辑起点
     * @param end      逻辑终点
     * @param count    期望主刻度数（LabPlot 默认 6）
     * @return         主刻度逻辑位置列表（升序）
     */
    fun autoMajorTicks(
        scale: PlotAxisScale,
        start: Double,
        end: Double,
        count: Int = 6,
    ): List<Double> {
        if (count <= 0 || abs(end - start) < 1e-15) return listOf(start)
        val spacing = autoSpacing(scale, start, end, count.coerceAtMost(MAX_MAJOR_TICKS))
        return ticksFromSpacing(scale, start, end, spacing)
    }

    /**
     * nice numbers 间距计算 — 移植自 calculateAutoParameters。
     * 返回主刻度间距（逻辑值，带符号）。
     */
    fun autoSpacing(
        scale: PlotAxisScale,
        start: Double,
        end: Double,
        count: Int,
    ): Double {
        val diff = end - start
        val absDiff = abs(diff)
        if (absDiff < 1e-15 || count <= 0) return absDiff

        // 对数/平方根尺度：在变换域内计算间距
        val tStart = transformForScale(scale, start)
        val tEnd = transformForScale(scale, end)
        val tDiff = abs(tEnd - tStart)
        if (tDiff < 1e-15) return diff / count

        // 1. 计算量级 B：B = floor(log10(tDiff / count))
        val b = floor(log10(tDiff / count))
        val pow10b = 10.0.pow(b)
        // 2. 三个候选间距 {1, 2, 5} × 10^B（在变换域内）
        val d1 = 1.0 * pow10b
        val d2 = 2.0 * pow10b
        val d5 = 5.0 * pow10b
        // 3. 候选总跨度
        val r1 = d1 * count
        val r2 = d2 * count
        val r5 = d5 * count
        // 4. 选最小化 |rX - tDiff| 的间距
        val s1 = abs(r1 - tDiff)
        val s2 = abs(r2 - tDiff)
        val s5 = abs(r5 - tDiff)
        val tSpacing = when {
            s1 <= s2 && s1 <= s5 -> d1
            s2 <= s5 -> if (count == 2 && r2 > tDiff) d1 else d2
            else -> if (count == 2 && r5 > tDiff) d2 else d5
        }
        // 5. 反变换回逻辑域（对数/平方根的间距需反变换）
        val spacing = inverseSpacingForScale(scale, tSpacing)
        return if (diff < 0) -abs(spacing) else abs(spacing)
    }

    /**
     * 由间距生成刻度位置列表 — 移植自 retransformTicks 主循环。
     * 各尺度公式见类注释。
     */
    fun ticksFromSpacing(
        scale: PlotAxisScale,
        start: Double,
        end: Double,
        spacing: Double,
    ): List<Double> {
        if (abs(spacing) < 1e-15) return listOf(start)
        val (s, e) = if (start <= end) start to end else end to start
        val absSpacing = abs(spacing)
        val alignedStart = alignStartToGrid(scale, s, absSpacing)
        val result = mutableListOf<Double>()
        var i = 0
        while (true) {
            val pos = positionAt(scale, alignedStart, absSpacing, i)
            if (pos > e + absSpacing * 1e-9) break
            if (pos >= s - absSpacing * 1e-9) {
                // 近零保护：|pos| < 1e-15 * spacing 时归零
                val corrected = if (abs(pos) < 1e-15 * absSpacing) 0.0 else pos
                result.add(corrected)
            }
            i++
            if (result.size >= MAX_MAJOR_TICKS) break
        }
        return result
    }

    /**
     * 次刻度位置（在相邻主刻度间均匀插入 [minorCount] 个）。
     */
    fun minorTicks(
        scale: PlotAxisScale,
        majorTicks: List<Double>,
        minorCount: Int,
    ): List<Double> {
        if (minorCount <= 0 || majorTicks.size < 2) return emptyList()
        val result = mutableListOf<Double>()
        for (i in 0 until majorTicks.size - 1) {
            val a = majorTicks[i]
            val b = majorTicks[i + 1]
            for (j in 1..minorCount) {
                val t = j.toDouble() / (minorCount + 1)
                // 在变换域内线性插值，再反变换（保证对数尺度下次刻度也是等比分布）
                val ta = transformForScale(scale, a)
                val tb = transformForScale(scale, b)
                val tPos = ta + (tb - ta) * t
                result.add(inverseTransformForScale(scale, tPos))
            }
        }
        return result
    }

    // -------------------------------------------------------------------------
    // 尺度变换辅助
    // -------------------------------------------------------------------------

    /** 逻辑值 → 变换域值（用于 nice numbers 计算） */
    private fun transformForScale(scale: PlotAxisScale, x: Double): Double = when (scale) {
        PlotAxisScale.Linear -> x
        PlotAxisScale.Log10 -> if (x > 0) log10(x) else 0.0
        PlotAxisScale.Log2 -> if (x > 0) log2(x) else 0.0
        PlotAxisScale.Ln -> if (x > 0) kotlin.math.log(E, x) else 0.0
        PlotAxisScale.Sqrt -> if (x >= 0) sqrt(x) else 0.0
    }

    /** 变换域值 → 逻辑值 */
    private fun inverseTransformForScale(scale: PlotAxisScale, t: Double): Double = when (scale) {
        PlotAxisScale.Linear -> t
        PlotAxisScale.Log10 -> 10.0.pow(t)
        PlotAxisScale.Log2 -> 2.0.pow(t)
        PlotAxisScale.Ln -> E.pow(t)
        PlotAxisScale.Sqrt -> t * t
    }

    /** 变换域间距 → 逻辑域间距 */
    private fun inverseSpacingForScale(scale: PlotAxisScale, tSpacing: Double): Double = when (scale) {
        PlotAxisScale.Linear -> tSpacing
        // 对数/平方根的"间距"语义在变换域；ticksFromSpacing 内部会按尺度生成位置
        PlotAxisScale.Log10, PlotAxisScale.Log2, PlotAxisScale.Ln, PlotAxisScale.Sqrt -> tSpacing
    }

    /** 起点对齐到网格 — 移植自 calculateStartFromIncrement */
    private fun alignStartToGrid(scale: PlotAxisScale, start: Double, spacing: Double): Double = when (scale) {
        PlotAxisScale.Linear -> ceil(start / spacing - 1e-10) * spacing
        PlotAxisScale.Log10 -> 10.0.pow(ceil(log10(start.coerceAtLeast(1e-12)) / spacing - 1e-10) * spacing)
        PlotAxisScale.Log2 -> 2.0.pow(ceil(log2(start.coerceAtLeast(1e-12)) / spacing - 1e-10) * spacing)
        PlotAxisScale.Ln -> E.pow(ceil(kotlin.math.log(E, start.coerceAtLeast(1e-12)) / spacing - 1e-10) * spacing)
        PlotAxisScale.Sqrt -> {
            val s = sqrt(start.coerceAtLeast(0.0))
            ceil(s / spacing - 1e-10).pow(2.0)
        }
    }

    private fun ceil(x: Double): Double = kotlin.math.ceil(x)

    /** 给定起点、间距、索引 i，计算第 i 个刻度位置 — 移植自 retransformTicks */
    private fun positionAt(scale: PlotAxisScale, start: Double, spacing: Double, i: Int): Double = when (scale) {
        PlotAxisScale.Linear -> start + spacing * i
        PlotAxisScale.Log10 -> start * 10.0.pow(spacing * i)
        PlotAxisScale.Log2 -> start * 2.0.pow(spacing * i)
        PlotAxisScale.Ln -> start * E.pow(spacing * i)
        PlotAxisScale.Sqrt -> {
            val s = sqrt(start.coerceAtLeast(0.0))
            (s + spacing * i).let { it * it }
        }
    }

    // -------------------------------------------------------------------------
    // 标签格式化 — 移植自 Axis.cpp retransformTickLabelStrings
    // -------------------------------------------------------------------------

    /**
     * 格式化刻度标签 — 自动选择定点/科学计数法。
     *
     * 阈值（LabPlot 默认）：
     *   |v| > 1e4  或  (1e-16 < |v| < 1e-4)  → 科学计数法
     *   否则                                     → 定点
     */
    fun formatTickLabel(value: Double, precision: Int = 2): String {
        if (value == 0.0) return "0"
        val absV = abs(value)
        return when {
            absV > 1e4 -> formatScientific(value, precision)
            absV in 1e-16..1e-4 -> formatScientific(value, precision)
            else -> formatDecimal(value, precision)
        }
    }

    /** 定点格式化 — 移植自 nsl_math_round_places */
    fun formatDecimal(value: Double, places: Int): String {
        if (value.isNaN()) return "NaN"
        // 处理 -0
        val v = if (value == 0.0) 0.0 else value
        val rounded = roundToPlaces(v, places)
        val s = if (places <= 0) rounded.toLong().toString()
        else {
            val pattern = "%.${places}f"
            String.format(java.util.Locale.US, pattern, rounded)
        }
        // 去除 -0
        return if (s == "-0" || s == "-0.0" || s == "-0.00") s.trimStart('-') else s
    }

    /** 科学计数法格式化 — aEb 形式 */
    fun formatScientific(value: Double, precision: Int): String {
        if (value == 0.0) return "0"
        val (frac, exp) = frexp10(value)
        val fracStr = if (precision <= 0) round(frac).toLong().toString()
        else String.format(java.util.Locale.US, "%.${precision}f", frac)
        return "${fracStr}e$exp"
    }

    /** 拆分 x = frac × 10^exp，frac ∈ [1, 10) — 移植自 nsl_math_frexp10 */
    private fun frexp10(x: Double): Pair<Double, Int> {
        if (x == 0.0) return 0.0 to 0
        val absX = abs(x)
        var exp = floor(log10(absX)).toInt()
        var frac = absX / 10.0.pow(exp)
        // 修正边界：frac 应在 [1, 10)
        if (frac >= 10.0) { frac /= 10.0; exp++ }
        else if (frac < 1.0) { frac *= 10.0; exp-- }
        return (if (x < 0) -frac else frac) to exp
    }

    /** 四舍五入到 n 位小数 — 移植自 nsl_math_round_places */
    private fun roundToPlaces(value: Double, places: Int): Double {
        if (places <= 0) return (value.toLong().toDouble())
        val factor = 10.0.pow(places)
        return round(value * factor) / factor
    }
}

/**
 * 一条坐标轴的完整刻度信息（主刻度 + 次刻度 + 标签）。
 */
data class PlotTickSet(
    val major: List<Double>,
    val minor: List<Double>,
    val labels: List<String>,
) {
    companion object {
        /**
         * 生成一条坐标轴的完整刻度。
         * @param scale     尺度
         * @param start     逻辑起点
         * @param end       逻辑终点
         * @param majorCount 期望主刻度数
         * @param minorCount 相邻主刻度间次刻度数
         * @param precision  标签小数位数
         */
        fun generate(
            scale: PlotAxisScale,
            start: Double,
            end: Double,
            majorCount: Int = 6,
            minorCount: Int = 1,
            precision: Int = 2,
        ): PlotTickSet {
            val major = PlotTicks.autoMajorTicks(scale, start, end, majorCount)
            val minor = PlotTicks.minorTicks(scale, major, minorCount)
            val labels = major.map { PlotTicks.formatTickLabel(it, precision) }
            return PlotTickSet(major, minor, labels)
        }
    }
}
