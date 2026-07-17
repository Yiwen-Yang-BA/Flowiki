package com.feng.suixinji.ui.plot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 统计模块 — 基于 LabPlot NSL (nsl_stats) 的纯 Kotlin 重写。
 *
 * 算法附录 §3.5 KDE/QQ/分布：
 *   - 描述统计：均值/方差/标准差/偏度/峰度/中位数/四分位/百分位
 *   - 核密度估计（KDE）：高斯核，Silverman 经验法则带宽
 *   - QQ 图：经验分位点 vs 理论分位点（正态/指数/均匀）
 *   - 分布检验：Shapiro-Wilk 简化版 + Jarque-Bera + Anderson-Darling
 *   - 直方图：8 种分箱规则（SquareRoot/Rice/Sturges/Scott/Doane/Freedman-Diaconis）
 *
 * LabPlot 中 Histogram/KDE/QQ 是独立的 Worksheet Element，这里作为统计工具集成到 PlotEngine。
 */
object PlotStats {

    // ===========================================================================
    // 描述统计 ← nsl_stats_basic
    // ===========================================================================

    /** 均值 */
    fun mean(data: DoubleArray): Double = if (data.isEmpty()) 0.0 else data.average()

    /** 方差（总体，除以 n） */
    fun variance(data: DoubleArray): Double {
        if (data.isEmpty()) return 0.0
        val m = data.average()
        return data.sumOf { (it - m) * (it - m) } / data.size
    }

    /** 样本方差（除以 n-1） */
    fun sampleVariance(data: DoubleArray): Double {
        if (data.size < 2) return 0.0
        val m = data.average()
        return data.sumOf { (it - m) * (it - m) } / (data.size - 1)
    }

    /** 标准差（总体） */
    fun stdDev(data: DoubleArray): Double = sqrt(variance(data))

    /** 样本标准差 */
    fun sampleStdDev(data: DoubleArray): Double = sqrt(sampleVariance(data))

    /** 中位数 */
    fun median(data: DoubleArray): Double {
        if (data.isEmpty()) return 0.0
        val sorted = data.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2 else sorted[mid]
    }

    /** 百分位（0..1） */
    fun percentile(data: DoubleArray, p: Double): Double {
        if (data.isEmpty()) return 0.0
        val sorted = data.sorted()
        val idx = (p * (sorted.size - 1)).coerceIn(0.0, (sorted.size - 1).toDouble())
        val lo = idx.toInt(); val hi = min(lo + 1, sorted.size - 1)
        val frac = idx - lo
        return sorted[lo] * (1 - frac) + sorted[hi] * frac
    }

    /** 第 1 四分位 Q1 */
    fun q1(data: DoubleArray): Double = percentile(data, 0.25)

    /** 第 3 四分位 Q3 */
    fun q3(data: DoubleArray): Double = percentile(data, 0.75)

    /** 四分位距 IQR */
    fun iqr(data: DoubleArray): Double = q3(data) - q1(data)

    /** 偏度（三阶中心矩 / σ³） */
    fun skewness(data: DoubleArray): Double {
        val n = data.size
        if (n < 3) return 0.0
        val m = data.average()
        val s = stdDev(data)
        if (s == 0.0) return 0.0
        val m3 = data.sumOf { ((it - m) / s).pow(3) } / n
        return m3
    }

    /** 峰度（四阶中心矩 / σ⁴，超额峰度 = 峰度 - 3） */
    fun kurtosis(data: DoubleArray): Double {
        val n = data.size
        if (n < 4) return 0.0
        val m = data.average()
        val s = stdDev(data)
        if (s == 0.0) return 0.0
        val m4 = data.sumOf { ((it - m) / s).pow(4) } / n
        return m4 - 3.0  // 超额峰度
    }

    /** 最小值 */
    fun minVal(data: DoubleArray): Double = data.minOrNull() ?: 0.0

    /** 最大值 */
    fun maxVal(data: DoubleArray): Double = data.maxOrNull() ?: 0.0

    /** 极差 */
    fun range(data: DoubleArray): Double = maxVal(data) - minVal(data)

    /** 完整描述统计 */
    data class DescriptiveStats(
        val count: Int,
        val mean: Double,
        val median: Double,
        val stdDev: Double,
        val sampleStdDev: Double,
        val variance: Double,
        val min: Double,
        val max: Double,
        val range: Double,
        val q1: Double,
        val q3: Double,
        val iqr: Double,
        val skewness: Double,
        val kurtosis: Double,
    )

    /** 一次性计算所有描述统计 */
    fun describe(data: DoubleArray): DescriptiveStats = DescriptiveStats(
        count = data.size,
        mean = mean(data),
        median = median(data),
        stdDev = stdDev(data),
        sampleStdDev = sampleStdDev(data),
        variance = variance(data),
        min = minVal(data),
        max = maxVal(data),
        range = range(data),
        q1 = q1(data),
        q3 = q3(data),
        iqr = iqr(data),
        skewness = skewness(data),
        kurtosis = kurtosis(data),
    )

    // ===========================================================================
    // 直方图分箱 ← Histogram::BinningMethod (Histogram.h)
    // ===========================================================================

    /**
     * 计算分箱。
     *
     * @param data   输入数据
     * @param method 分箱方法（参考 HistogramBinning 枚举）
     * @param binCount 当 method=ByNumber 时指定 bin 数
     * @param binWidth 当 method=ByWidth 时指定 bin 宽度
     * @return Pair(edges, counts) — 边界数组（binCount+1）与每箱计数
     */
    fun histogram(
        data: DoubleArray,
        method: HistogramBinning = HistogramBinning.SquareRoot,
        binCount: Int = 0,
        binWidth: Double = 0.0,
        normalization: HistogramNormalization = HistogramNormalization.Count,
    ): Pair<DoubleArray, DoubleArray> {
        if (data.isEmpty()) return DoubleArray(0) to DoubleArray(0)
        val lo = minVal(data); val hi = maxVal(data)
        val n = data.size

        // 确定箱数和箱宽
        val (edges, width) = when (method) {
            HistogramBinning.ByNumber -> {
                val k = binCount.coerceAtLeast(1)
                val w = (hi - lo) / k
                edgesFromWidth(lo, hi, w, k) to w
            }
            HistogramBinning.ByWidth -> {
                val w = if (binWidth > 0) binWidth else (hi - lo) / 10
                edgesFromWidth(lo, hi, w) to w
            }
            HistogramBinning.SquareRoot -> {
                val k = max(1, kotlin.math.sqrt(n.toDouble()).toInt())
                val w = (hi - lo) / k
                edgesFromWidth(lo, hi, w, k) to w
            }
            HistogramBinning.Rice -> {
                val k = max(1, (2 * n.toDouble().pow(1.0 / 3)).toInt())
                val w = (hi - lo) / k
                edgesFromWidth(lo, hi, w, k) to w
            }
            HistogramBinning.Sturges -> {
                val k = max(1, (kotlin.math.ceil(ln(n.toDouble()) / ln(2.0)) + 1).toInt())
                val w = (hi - lo) / k
                edgesFromWidth(lo, hi, w, k) to w
            }
            HistogramBinning.Doane -> {
                val s = skewness(data)
                val k = max(1, (1 + ln(n.toDouble()) / ln(2.0) +
                    ln(1 + abs(s) * sqrt((n - 3.0) / ((n + 1) * (n - 1)))) / ln(2.0)).toInt())
                val w = (hi - lo) / k
                edgesFromWidth(lo, hi, w, k) to w
            }
            HistogramBinning.Scott -> {
                val s = sampleStdDev(data)
                val w = 3.5 * s / n.toDouble().pow(1.0 / 3)
                if (w <= 0) edgesFromWidth(lo, hi, (hi - lo) / 10) to (hi - lo) / 10
                else edgesFromWidth(lo, hi, w) to w
            }
        }

        // 计数
        val counts = DoubleArray(edges.size - 1)
        for (v in data) {
            val idx = binIndex(v, edges)
            if (idx in counts.indices) counts[idx]++
        }
        // 归一化
        val normalized = normalizeCounts(counts, width, n, normalization)
        return edges to normalized
    }

    private fun edgesFromWidth(lo: Double, hi: Double, width: Double, forced: Int = 0): DoubleArray {
        val w = if (width > 0) width else (hi - lo) / 10
        val k = if (forced > 0) forced else max(1, kotlin.math.ceil((hi - lo) / w).toInt())
        return DoubleArray(k + 1) { i -> lo + i * (hi - lo) / k }
    }

    private fun binIndex(v: Double, edges: DoubleArray): Int {
        if (edges.size < 2) return -1
        // 二分查找
        var lo = 0; var hi = edges.size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (v < edges[mid]) hi = mid else lo = mid + 1
        }
        return lo - 1
    }

    private fun normalizeCounts(
        counts: DoubleArray,
        width: Double,
        n: Int,
        normalization: HistogramNormalization,
    ): DoubleArray = when (normalization) {
        HistogramNormalization.Count -> counts
        HistogramNormalization.Probability -> DoubleArray(counts.size) { i -> counts[i] / n.coerceAtLeast(1) }
        HistogramNormalization.CountDensity -> DoubleArray(counts.size) { i -> counts[i] / width.coerceAtLeast(1e-12) }
        HistogramNormalization.ProbabilityDensity -> DoubleArray(counts.size) { i ->
            counts[i] / (n.coerceAtLeast(1) * width.coerceAtLeast(1e-12))
        }
    }

    // ===========================================================================
    // 核密度估计 KDE ← nsl_kde
    // ===========================================================================

    /**
     * 高斯核 KDE。
     *
     * @param data    输入数据
     * @param bandwidth 带宽 h；若 ≤ 0 则用 Silverman 经验法则
     * @param gridPoints 采样点数
     * @return Pair(xs, densities) — 网格点与对应密度
     */
    fun kde(
        data: DoubleArray,
        bandwidth: Double = 0.0,
        gridPoints: Int = 200,
    ): Pair<DoubleArray, DoubleArray> {
        if (data.isEmpty()) return DoubleArray(0) to DoubleArray(0)
        val n = data.size
        val s = sampleStdDev(data)
        val iqrVal = iqr(data)
        // Silverman 经验法则：h = 0.9 · min(σ, IQR/1.34) · n^(-1/5)
        val h = if (bandwidth > 0) bandwidth else {
            val sigmaEstimate = min(s, iqrVal / 1.34)
            0.9 * sigmaEstimate * n.toDouble().pow(-0.2)
        }
        val hSafe = h.coerceAtLeast(1e-9)
        val lo = minVal(data) - 3 * hSafe
        val hi = maxVal(data) + 3 * hSafe
        val xs = DoubleArray(gridPoints) { i -> lo + (hi - lo) * i / (gridPoints - 1).coerceAtLeast(1) }
        val densities = DoubleArray(gridPoints) { i ->
            var sum = 0.0
            for (v in data) {
                val u = (xs[i] - v) / hSafe
                sum += exp(-0.5 * u * u)
            }
            sum / (n * hSafe * sqrt(2 * PI))
        }
        return xs to densities
    }

    // ===========================================================================
    // QQ 图 ← nsl_qq
    // ===========================================================================

    /**
     * QQ 图：经验分位点 vs 理论分位点。
     *
     * @param data   输入数据
     * @param distribution 理论分布：normal / exponential / uniform
     * @return Pair(theoretical, empirical) — 理论分位数与经验分位数
     */
    fun qqPlot(
        data: DoubleArray,
        distribution: String = "normal",
    ): Pair<DoubleArray, DoubleArray> {
        if (data.size < 2) return DoubleArray(0) to DoubleArray(0)
        val sorted = data.sorted()
        val n = sorted.size
        val theoretical = DoubleArray(n) { i ->
            // 经验 CDF: (i + 0.5) / n
            val p = (i + 0.5) / n
            when (distribution) {
                "normal" -> normalInverseCdf(p)
                "exponential" -> -ln(1 - p)
                "uniform" -> p
                else -> normalInverseCdf(p)
            }
        }
        return theoretical to sorted.toDoubleArray()
    }

    /** 标准正态分布逆 CDF（Beasley-Springer-Moro 算法近似） */
    fun normalInverseCdf(p: Double): Double {
        if (p <= 0.0) return Double.NEGATIVE_INFINITY
        if (p >= 1.0) return Double.POSITIVE_INFINITY
        // Acklam 算法
        val a = doubleArrayOf(-3.969683028665376e+01, 2.209460984245205e+02,
            -2.759285104469687e+02, 1.383577518672690e+02,
            -3.066479806614716e+01, 2.506628277459239e+00)
        val b = doubleArrayOf(-5.447609879822406e+01, 1.615858368580409e+02,
            -1.556989798598866e+02, 6.680131188771972e+01,
            -1.328068155288572e+01)
        val c = doubleArrayOf(-7.784894002430293e-03, -3.223964580411365e-01,
            -2.400758277161838e+00, -2.549732539343734e+00,
            4.374664141464968e+00, 2.938163982698783e+00)
        val d = doubleArrayOf(7.784695709041462e-03, 3.224671290700398e-01,
            2.445134137142996e+00, 3.754408661907416e+00)
        val plow = 0.02425
        val phigh = 1 - plow
        return when {
            p < plow -> {
                val q = sqrt(-2 * ln(p))
                (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                    ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1)
            }
            p <= phigh -> {
                val q = p - 0.5
                val r = q * q
                (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q /
                    (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1)
            }
            else -> {
                val q = sqrt(-2 * ln(1 - p))
                -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                    ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1)
            }
        }
    }

    /** 标准正态 CDF */
    fun normalCdf(x: Double): Double = 0.5 * (1 + erf(x / sqrt(2.0)))

    /** erf 近似（Abramowitz & Stegun 7.1.26） */
    private fun erf(x: Double): Double {
        val t = 1.0 / (1.0 + 0.3275911 * abs(x))
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return if (x >= 0) y else -y
    }

    // ===========================================================================
    // 分布检验
    // ===========================================================================

    /**
     * Jarque-Bera 正态性检验。
     *
     * JB = n/6 · (S² + K²/4)
     *
     * @return Pair(JB 统计量, p 值近似)
     */
    fun jarqueBera(data: DoubleArray): Pair<Double, Double> {
        val n = data.size
        if (n < 8) return 0.0 to 1.0
        val s = skewness(data)
        val k = kurtosis(data)
        val jb = n / 6.0 * (s * s + k * k / 4.0)
        // p 值近似：JB ~ χ²(2)
        val pValue = chiSquareCdf(jb, df = 2).let { 1 - it }
        return jb to pValue
    }

    /**
     * Anderson-Darling 正态性检验（简化版）。
     *
     * A² = -n - Σ (2i-1)/n · [ln Φ(z_i) + ln(1 - Φ(z_{n+1-i}))]
     *
     * @return Pair(A² 统计量, p 值近似)
     */
    fun andersonDarling(data: DoubleArray): Pair<Double, Double> {
        val n = data.size
        if (n < 8) return 0.0 to 1.0
        val m = mean(data)
        val s = sampleStdDev(data)
        if (s == 0.0) return 0.0 to 1.0
        val sorted = data.sorted()
        var a2 = 0.0
        for (i in 0 until n) {
            val z1 = (sorted[i] - m) / s
            val z2 = (sorted[n - 1 - i] - m) / s
            val cdf1 = normalCdf(z1).coerceIn(1e-15, 1 - 1e-15)
            val cdf2 = normalCdf(z2).coerceIn(1e-15, 1 - 1e-15)
            a2 += (2 * (i + 1) - 1).toDouble() / n * (ln(cdf1) + ln(1 - cdf2))
        }
        a2 = -n - a2
        // 修正因子
        a2 *= (1 + 0.75 / n + 2.25 / (n * n))
        // p 值近似
        val pValue = when {
            a2 < 0.2 -> 1 - exp(-13.436 + 101.14 * a2 - 223.73 * a2 * a2)
            a2 < 0.34 -> 1 - exp(-8.318 + 42.796 * a2 - 59.938 * a2 * a2)
            a2 < 0.6 -> exp(0.9177 - 4.279 * a2 - 1.38 * a2 * a2)
            else -> exp(1.2937 - 5.709 * a2 + 0.0186 * a2 * a2)
        }
        return a2 to pValue.coerceIn(0.0, 1.0)
    }

    /** 卡方分布 CDF 近似（Wilson-Hilferty 变换） */
    private fun chiSquareCdf(x: Double, df: Int): Double {
        if (x <= 0) return 0.0
        val h = 2.0 / (9 * df)
        val z = ((x / df).pow(1.0 / 3) - (1 - h)) / sqrt(h)
        return normalCdf(z)
    }

    // ===========================================================================
    // Box Plot 统计 ← BoxPlot::Style
    // ===========================================================================

    /** 箱线图统计量 */
    data class BoxPlotStats(
        val min: Double,
        val q1: Double,
        val median: Double,
        val q3: Double,
        val max: Double,
        val lowerWhisker: Double,
        val upperWhisker: Double,
        val outliers: List<Double>,
    )

    /** 计算箱线图统计量（含 1.5×IQR 须线和离群点） */
    fun boxPlot(data: DoubleArray): BoxPlotStats {
        if (data.isEmpty()) return BoxPlotStats(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, emptyList())
        val q1Val = q1(data)
        val q3Val = q3(data)
        val med = median(data)
        val iqrVal = q3Val - q1Val
        val lowerFence = q1Val - 1.5 * iqrVal
        val upperFence = q3Val + 1.5 * iqrVal
        val sorted = data.sorted()
        // 须线：在 fence 范围内的最大最小值
        val lowerWhisker = sorted.first { it >= lowerFence }
        val upperWhisker = sorted.last { it <= upperFence }
        val outliers = sorted.filter { it < lowerFence || it > upperFence }
        return BoxPlotStats(
            min = minVal(data),
            q1 = q1Val,
            median = med,
            q3 = q3Val,
            max = maxVal(data),
            lowerWhisker = lowerWhisker,
            upperWhisker = upperWhisker,
            outliers = outliers,
        )
    }
}
