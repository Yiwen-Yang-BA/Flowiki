package com.feng.suixinji.ui.plot

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 分析叠加计算器 — 将 [PlotAnalysis] 转换为可渲染的数据 + 拟合结果。
 *
 * M3 实现范围：
 * - [PlotAnalysis.PolynomialFit] — 多项式最小二乘 + 采样曲线
 * - [PlotAnalysis.NonlinearFit]  — Levenberg-Marquardt + 模型库 + 采样曲线
 * - [PlotAnalysis.Smoothing]     — 移动平均 / Savitzky-Golay 平滑
 * - [PlotAnalysis.Calculus]      — 数值微分 / 积分
 * - [PlotAnalysis.Interpolation] — 复用 PlotSpline（linear/cspline/akima）
 *
 * M4-M7 里程碑将接入：
 * - [PlotAnalysis.SignalProcessing] / [PlotAnalysis.FFTFilter]（M4 信号处理）
 * - [PlotAnalysis.BaselineCorrection] / [PlotAnalysis.DataReduction]（M5 数据工作流）
 */
object PlotAnalysisEngine {

    /** 采样曲线的默认点数 */
    const val DEFAULT_SAMPLE_COUNT = 200

    /**
     * 计算分析叠加。
     *
     * @param analysis 分析配置
     * @param content  图表内容（用于查找目标系列与列）
     * @return 渲染数据；若数据不足或分析类型未实现，返回 null
     */
    fun compute(analysis: PlotAnalysis, content: PlotContent): AnalysisOutput? {
        val series = content.series.firstOrNull { it.name == analysis.targetSeriesName } ?: return null
        val xs = content.columnByName(series.xColumnName)?.numericValues() ?: return null
        val ys = content.columnByName(series.yColumnName)?.numericValues() ?: return null
        val n = min(xs.size, ys.size)
        if (n < 2) return null

        // 提取有效点（跳过 NaN）
        val validXs = mutableListOf<Double>(); val validYs = mutableListOf<Double>()
        for (i in 0 until n) {
            if (!xs[i].isNaN() && !ys[i].isNaN()) {
                validXs.add(xs[i]); validYs.add(ys[i])
            }
        }
        if (validXs.size < 2) return null

        return when (analysis) {
            is PlotAnalysis.PolynomialFit -> computePolynomial(analysis, series, validXs, validYs)
            is PlotAnalysis.NonlinearFit -> computeNonlinear(analysis, series, validXs, validYs)
            is PlotAnalysis.Smoothing -> computeSmoothing(analysis, series, validXs, validYs)
            is PlotAnalysis.Calculus -> computeCalculus(analysis, series, validXs, validYs)
            is PlotAnalysis.Interpolation -> computeInterpolation(analysis, series, validXs, validYs)
            is PlotAnalysis.SignalProcessing -> computeSignal(analysis, series, validXs, validYs)
            is PlotAnalysis.FFTFilter -> computeFFTFilter(analysis, series, validXs, validYs)
            is PlotAnalysis.BaselineCorrection -> computeBaseline(analysis, series, validXs, validYs)
            is PlotAnalysis.DataReduction -> computeReduction(analysis, series, validXs, validYs)
            is PlotAnalysis.Statistics -> computeStatistics(analysis, content, series, validXs, validYs)
        }
    }

    // -------------------------------------------------------------------------
    // 多项式拟合
    // -------------------------------------------------------------------------

    private fun computePolynomial(
        analysis: PlotAnalysis.PolynomialFit,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val degree = analysis.degree.coerceIn(1, 9)
        val xArr = xs.toDoubleArray(); val yArr = ys.toDoubleArray()
        val result = PlotFit.fitPolynomial(xArr, yArr, degree) ?: return null

        // 采样曲线（在数据 x 范围内均匀采样）
        val xMin = xs.min(); val xMax = xs.max()
        val points = sampleCurve(DEFAULT_SAMPLE_COUNT, xMin, xMax) { x ->
            PlotFit.evaluatePolynomial(result.params, x)
        }
        return AnalysisOutput(
            points = points,
            color = series.color,
            lineWidth = (series.lineWidth + 0.5f).coerceAtMost(4f),
            lineType = PlotLineType.Line,
            dashPattern = listOf(12f, 6f),  // 虚线区分拟合曲线
            fitResult = result,
            label = "多项式 ${degree} 次拟合",
        )
    }

    // -------------------------------------------------------------------------
    // 非线性拟合
    // -------------------------------------------------------------------------

    private fun computeNonlinear(
        analysis: PlotAnalysis.NonlinearFit,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val model = FitModel.fromTag(analysis.category, analysis.modelTag)
        val xArr = xs.toDoubleArray(); val yArr = ys.toDoubleArray()

        // 初值：优先用用户提供的，否则用模型启发式估计
        val initial = parseInitialParams(analysis.initialParams, model, xArr, yArr)
        if (initial.size != model.paramNames.size) return null

        val result = PlotFit.fitNonlinear(
            xs = xArr,
            ys = yArr,
            model = model,
            initialParams = initial,
            maxIterations = analysis.maxIterations.coerceIn(10, 2000),
            eps = analysis.eps.coerceIn(1e-10, 1e-2),
        )

        // 采样曲线
        val xMin = xs.min(); val xMax = xs.max()
        val points = sampleCurve(DEFAULT_SAMPLE_COUNT, xMin, xMax) { x ->
            model.evaluate(result.params, x)
        }
        return AnalysisOutput(
            points = points,
            color = series.color,
            lineWidth = (series.lineWidth + 0.5f).coerceAtMost(4f),
            lineType = PlotLineType.Line,
            dashPattern = listOf(12f, 6f),
            fitResult = result,
            label = model.name,
        )
    }

    /** 解析用户输入的初始参数（逗号分隔），失败时回退到模型启发式 */
    private fun parseInitialParams(
        text: String,
        model: FitModel,
        xs: DoubleArray,
        ys: DoubleArray,
    ): DoubleArray {
        val trimmed = text.trim()
        if (trimmed.isNotEmpty()) {
            val parts = trimmed.split(",", " ", ";").filter { it.isNotBlank() }
            val parsed = parts.mapNotNull { it.toDoubleOrNull() }
            if (parsed.size == model.paramNames.size) return parsed.toDoubleArray()
        }
        return runCatching { model.initialParams(xs, ys) }.getOrDefault(DoubleArray(model.paramNames.size) { 1.0 })
    }

    // -------------------------------------------------------------------------
    // 平滑 ← nsl_smooth_type
    // -------------------------------------------------------------------------

    private fun computeSmoothing(
        analysis: PlotAnalysis.Smoothing,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val window = analysis.windowSize.coerceIn(2, ys.size)
        val smoothed = when (analysis.method) {
            "moving_average" -> movingAverage(ys, window, analysis.weightType, analysis.padMode)
            "savitzky_golay" -> savitzkyGolay(ys, window, analysis.sgOrder)
            "percentile" -> percentileFilter(ys, window, analysis.percentile)
            "lowess" -> movingAverage(ys, window, analysis.weightType, analysis.padMode)  // 简化为加权移动平均
            else -> movingAverage(ys, window, analysis.weightType, analysis.padMode)
        }
        val points = xs.zip(smoothed)
        return AnalysisOutput(
            points = points,
            color = series.color,
            lineWidth = series.lineWidth,
            lineType = PlotLineType.Line,
            dashPattern = emptyList(),
            fitResult = null,
            label = "平滑 (${analysis.method})",
        )
    }

    /** 移动平均 ← nsl_smooth_movmean */
    private fun movingAverage(ys: List<Double>, window: Int, weight: String, pad: String): List<Double> {
        val n = ys.size
        val half = window / 2
        val padded = padSequence(ys, half, pad)
        return List(n) { i ->
            val windowVals = padded.subList(i, i + 2 * half + 1)
            when (weight) {
                "uniform" -> windowVals.average()
                "triangular" -> weightedAverage(windowVals) { j -> 1.0 - abs(j - half) / (half + 1.0) }
                "binomial" -> weightedAverage(windowVals) { j -> binomialWeight(2 * half, j) }
                "parabolic", "quartic", "triweight", "tricube", "cosine" -> weightedAverage(windowVals) { j ->
                    val d = (j - half) / (half + 1.0)
                    when (weight) {
                        "parabolic" -> 1.0 - d * d
                        "quartic" -> (1.0 - d * d).pow(2)
                        "triweight" -> (1.0 - d * d).pow(3)
                        "tricube" -> (1.0 - abs(d).pow(3)).pow(3)
                        "cosine" -> kotlin.math.cos(d * kotlin.math.PI / 2)
                        else -> 1.0
                    }
                }
                else -> windowVals.average()
            }
        }
    }

    private fun weightedAverage(vals: List<Double>, w: (Int) -> Double): Double {
        var s = 0.0; var sw = 0.0
        for (j in vals.indices) { val wi = w(j); s += vals[j] * wi; sw += wi }
        return if (sw > 0) s / sw else vals.average()
    }

    private fun binomialWeight(n: Int, k: Int): Double {
        var c = 1.0
        for (i in 0 until min(k, n - k)) c = c * (n - i) / (i + 1)
        return c
    }

    private fun padSequence(ys: List<Double>, half: Int, mode: String): List<Double> {
        if (half <= 0) return ys
        val n = ys.size
        return when (mode) {
            "mirror" -> {
                val left = (1..half).map { ys[min(half - it + 1, n - 1)].coerceAtLeast(0.0) }
                val right = (1..half).map { ys[max(n - 1 - half + it - 1, 0)] }
                left + ys + right
            }
            "constant" -> List(half) { 0.0 } + ys + List(half) { 0.0 }
            "periodic" -> ys.takeLast(half) + ys + ys.take(half)
            // none / nearest / 其他：用端点复制补齐，避免越界
            else -> List(half) { ys.first() } + ys + List(half) { ys.last() }
        }
    }

    /** Savitzky-Golay 平滑 ← nsl_smooth_savgol（简化：最小二乘多项式拟合局部） */
    private fun savitzkyGolay(ys: List<Double>, window: Int, order: Int): List<Double> {
        if (ys.size < window) return ys
        val half = window / 2
        val n = ys.size
        val result = mutableListOf<Double>()
        for (i in 0 until n) {
            val left = max(0, i - half); val right = min(n - 1, i + half)
            val localXs = mutableListOf<Double>(); val localYs = mutableListOf<Double>()
            for (j in left..right) {
                localXs.add((j - i).toDouble()); localYs.add(ys[j])
            }
            if (localXs.size <= order) {
                result.add(ys[i]); continue
            }
            // 拟合多项式，取 i 处的值（即 c0）
            val fit = PlotFit.fitPolynomial(localXs.toDoubleArray(), localYs.toDoubleArray(), order)
            result.add(if (fit.converged) fit.params.getOrElse(0) { ys[i] } else ys[i])
        }
        return result
    }

    /** 百分位滤波 ← nsl_smooth_percentile */
    private fun percentileFilter(ys: List<Double>, window: Int, percentile: Double): List<Double> {
        val n = ys.size; val half = window / 2
        return List(n) { i ->
            val left = max(0, i - half); val right = min(n - 1, i + half)
            val sub = ys.subList(left, right + 1).sorted()
            val idx = (percentile * (sub.size - 1)).toInt().coerceIn(0, sub.size - 1)
            sub[idx]
        }
    }

    // -------------------------------------------------------------------------
    // 数值微积分 ← nsl_diff / nsl_int
    // -------------------------------------------------------------------------

    private fun computeCalculus(
        analysis: PlotAnalysis.Calculus,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val points = when (analysis.operation) {
            "derivative" -> computeDerivative(xs, ys, analysis.order, analysis.derivAccuracy)
            "integral" -> computeIntegral(xs, ys, analysis.order)
            else -> null
        } ?: return null
        return AnalysisOutput(
            points = points,
            color = series.color,
            lineWidth = series.lineWidth,
            lineType = PlotLineType.Line,
            dashPattern = listOf(8f, 4f),
            fitResult = null,
            label = if (analysis.operation == "derivative") "${analysis.order} 阶导数" else "积分",
        )
    }

    /** 数值微分 — 中心差分（2 阶或 4 阶精度） */
    private fun computeDerivative(
        xs: List<Double>,
        ys: List<Double>,
        order: Int,
        accuracy: Int,
    ): List<Pair<Double, Double>>? {
        val n = xs.size
        if (n < 5) return null
        val dx = xs[1] - xs[0]  // 假设等距
        var dy = ys.toDoubleArray()
        repeat(order) {
            dy = derivativeOnce(xs, dy, accuracy)
        }
        return xs.zip(dy.toList())
    }

    private fun derivativeOnce(xs: List<Double>, ys: DoubleArray, accuracy: Int): DoubleArray {
        val n = ys.size
        val result = DoubleArray(n)
        val h = if (xs.size > 1) xs[1] - xs[0] else 1.0
        for (i in 0 until n) {
            result[i] = when {
                i == 0 -> (ys[1] - ys[0]) / h  // 前向差分
                i == n - 1 -> (ys[n - 1] - ys[n - 2]) / h  // 后向差分
                accuracy == 4 && i in 2 until n - 2 -> {
                    // 4 阶中心差分：(-y[i+2] + 8y[i+1] - 8y[i-1] + y[i-2]) / (12h)
                    (-ys[i + 2] + 8 * ys[i + 1] - 8 * ys[i - 1] + ys[i - 2]) / (12 * h)
                }
                else -> {
                    // 2 阶中心差分：(y[i+1] - y[i-1]) / (2h)
                    (ys[i + 1] - ys[i - 1]) / (2 * h)
                }
            }
        }
        return result
    }

    /** 数值积分 — 矩形/梯形/Simpson/Simpson 3/8 */
    private fun computeIntegral(
        xs: List<Double>,
        ys: List<Double>,
        method: Int,
    ): List<Pair<Double, Double>>? {
        val n = xs.size
        if (n < 2) return null
        val cum = DoubleArray(n)
        for (i in 1 until n) {
            val h = xs[i] - xs[i - 1]
            val inc = when (method) {
                0 -> ys[i] * h  // 矩形（左）
                1 -> (ys[i] + ys[i - 1]) * h / 2  // 梯形
                2 -> if (i >= 2) {
                    // Simpson 1/3：用前一段和当前段
                    (ys[i - 2] + 4 * ys[i - 1] + ys[i]) * h / 3
                } else {
                    (ys[i] + ys[i - 1]) * h / 2
                }
                3 -> if (i >= 3) {
                    // Simpson 3/8
                    (ys[i - 3] + 3 * ys[i - 2] + 3 * ys[i - 1] + ys[i]) * h * 3 / 8
                } else {
                    (ys[i] + ys[i - 1]) * h / 2
                }
                else -> (ys[i] + ys[i - 1]) * h / 2
            }
            cum[i] = cum[i - 1] + inc
        }
        return xs.zip(cum.toList())
    }

    // -------------------------------------------------------------------------
    // 插值 ← nsl_interp_type
    // -------------------------------------------------------------------------

    private fun computeInterpolation(
        analysis: PlotAnalysis.Interpolation,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        if (xs.size < 2) return null
        val xArr = xs.toDoubleArray(); val yArr = ys.toDoubleArray()
        val resolution = analysis.resolution.coerceIn(10, 1000)
        val samplesPerSegment = max(1, resolution / xs.size)

        val points = when (analysis.method) {
            "linear" -> {
                // 线性插值：直接返回原点
                xs.zip(ys)
            }
            "cspline" -> runCatching {
                PlotSpline.cubicNatural(xArr, yArr, samplesPerSegment)
            }.getOrDefault(xs.zip(ys))
            "akima" -> runCatching {
                PlotSpline.akimaNatural(xArr, yArr, samplesPerSegment)
            }.getOrDefault(xs.zip(ys))
            "pchip" -> runCatching {
                // PCHIP：用三次样条近似（保形性弱化）
                PlotSpline.cubicNatural(xArr, yArr, samplesPerSegment)
            }.getOrDefault(xs.zip(ys))
            "steffen" -> runCatching {
                PlotSpline.cubicNatural(xArr, yArr, samplesPerSegment)
            }.getOrDefault(xs.zip(ys))
            else -> xs.zip(ys)
        }
        return AnalysisOutput(
            points = points,
            color = series.color,
            lineWidth = series.lineWidth,
            lineType = PlotLineType.Line,
            dashPattern = emptyList(),
            fitResult = null,
            label = "插值 (${analysis.method})",
        )
    }

    // -------------------------------------------------------------------------
    // 通用工具
    // -------------------------------------------------------------------------

    /** 在 [xMin, xMax] 区间均匀采样 [count] 个点，应用 [f] */
    private fun sampleCurve(count: Int, xMin: Double, xMax: Double, f: (Double) -> Double): List<Pair<Double, Double>> {
        if (xMax <= xMin) return listOf(xMin to f(xMin))
        val step = (xMax - xMin) / (count - 1).coerceAtLeast(1)
        return List(count) { i ->
            val x = xMin + i * step
            val y = runCatching { f(x) }.getOrDefault(Double.NaN)
            x to y
        }.filter { !it.first.isNaN() && !it.second.isNaN() }
    }

    // -------------------------------------------------------------------------
    // 信号处理 ← nsl_dft / nsl_hilbert / nsl_corr / nsl_conv
    // -------------------------------------------------------------------------

    private fun computeSignal(
        analysis: PlotAnalysis.SignalProcessing,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val n = ys.size
        if (n < 4) return null
        // 估计采样率：假设 xs 等距，取平均步长
        val dx = if (n > 1) (xs.last() - xs.first()) / (n - 1) else 1.0
        val samplingRate = if (dx > 0) 1.0 / dx else 1.0
        val yArr = ys.toDoubleArray()

        val (outXs, outYs, label) = when (analysis.operation) {
            "fft" -> {
                val (real, imag) = PlotSignal.fftReal(yArr, analysis.window)
                val spectrum = PlotSignal.computeSpectrum(
                    real, imag, samplingRate, analysis.resultType, analysis.twoSided
                )
                Triple(spectrum.freqs.toList(), spectrum.values.toList(),
                    "FFT (${analysis.resultType.tag})")
            }
            "hilbert" -> {
                val (_, h) = PlotSignal.hilbert(yArr)
                Triple(xs, h.toList(), "Hilbert 变换")
            }
            "autocorrelation" -> {
                val r = PlotSignal.autoCorrelate(yArr)
                // 自相关 lag 轴：从 -(n-1) 到 (n-1)
                val lags = List(r.size) { i -> (i - (n - 1)) * dx }
                Triple(lags, r.toList(), "自相关")
            }
            "crosscorrelation" -> {
                val r = PlotSignal.crossCorrelate(yArr, yArr.reversedArray())
                val lags = List(r.size) { i -> (i - (n - 1)) * dx }
                Triple(lags, r.toList(), "互相关")
            }
            "convolution" -> {
                val r = PlotSignal.convolve(yArr, yArr)
                val newXs = List(r.size) { i -> xs.first() + i * dx }
                Triple(newXs, r.toList(), "卷积")
            }
            else -> return null
        }
        return AnalysisOutput(
            points = outXs.zip(outYs),
            color = series.color,
            lineWidth = series.lineWidth,
            lineType = PlotLineType.Line,
            dashPattern = listOf(10f, 5f),
            fitResult = null,
            label = label,
        )
    }

    // -------------------------------------------------------------------------
    // FFT 滤波 ← nsl_filter
    // -------------------------------------------------------------------------

    private fun computeFFTFilter(
        analysis: PlotAnalysis.FFTFilter,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val n = ys.size
        if (n < 4) return null
        val dx = if (n > 1) (xs.last() - xs.first()) / (n - 1) else 1.0
        val samplingRate = if (dx > 0) 1.0 / dx else 1.0
        val yArr = ys.toDoubleArray()

        val filtered = PlotSignal.fftFilter(
            signal = yArr,
            samplingRate = samplingRate,
            filterType = analysis.filterType,
            filterForm = analysis.filterForm,
            order = analysis.order,
            cutoff = analysis.cutoff,
            bandwidth = analysis.bandwidth,
        )
        return AnalysisOutput(
            points = xs.zip(filtered.toList()),
            color = series.color,
            lineWidth = series.lineWidth + 0.3f,
            lineType = PlotLineType.Line,
            dashPattern = listOf(14f, 4f),
            fitResult = null,
            label = "FFT 滤波 (${analysis.filterType.tag}/${analysis.filterForm.tag})",
        )
    }

    // -------------------------------------------------------------------------
    // 基线校正 ← nsl_baseline
    // -------------------------------------------------------------------------

    private fun computeBaseline(
        analysis: PlotAnalysis.BaselineCorrection,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        if (ys.size < 2) return null
        val yArr = ys.toDoubleArray()
        val baseline = PlotBaseline.compute(
            y = yArr,
            method = analysis.method,
            smoothness = analysis.arplsSmoothness,
            ratio = analysis.arplsTerminationRatio,
            maxIter = analysis.arplsIterations,
        )
        return AnalysisOutput(
            points = xs.zip(baseline.toList()),
            color = series.color,
            lineWidth = series.lineWidth + 0.3f,
            lineType = PlotLineType.Line,
            dashPattern = listOf(8f, 4f),
            fitResult = null,
            label = "基线 (${analysis.method})",
        )
    }

    // -------------------------------------------------------------------------
    // 数据约简 ← nsl_geom_linesim
    // -------------------------------------------------------------------------

    private fun computeReduction(
        analysis: PlotAnalysis.DataReduction,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        if (xs.size < 3) return null
        val pts = xs.zip(ys)
        val reduced = PlotReduce.compute(
            points = pts,
            method = analysis.method,
            tolerance = analysis.tolerance,
            targetPointCount = analysis.targetPointCount,
        )
        return AnalysisOutput(
            points = reduced,
            color = series.color,
            lineWidth = series.lineWidth + 0.5f,
            lineType = PlotLineType.Line,
            dashPattern = emptyList(),
            fitResult = null,
            label = "约简 (${analysis.method}, ${reduced.size}/${pts.size})",
        )
    }

    // -------------------------------------------------------------------------
    // 统计分析 ← nsl_stats / Histogram / KDE / QQ / BoxPlot
    // -------------------------------------------------------------------------

    private fun computeStatistics(
        analysis: PlotAnalysis.Statistics,
        content: PlotContent,
        series: PlotSeries,
        xs: List<Double>,
        ys: List<Double>,
    ): AnalysisOutput? {
        val data = ys.toDoubleArray()
        if (data.size < 2) return null
        return when (analysis.operation) {
            "histogram" -> {
                val (edges, counts) = PlotStats.histogram(
                    data = data,
                    method = analysis.binning,
                    binCount = analysis.binCount,
                    binWidth = analysis.binWidth,
                    normalization = analysis.normalization,
                )
                // 用 bin 中心作为 x，counts 作为 y，阶梯线渲染
                val points = mutableListOf<Pair<Double, Double>>()
                for (i in counts.indices) {
                    val center = (edges[i] + edges[i + 1]) / 2
                    points.add(center to counts[i])
                }
                AnalysisOutput(
                    points = points,
                    color = series.color,
                    lineWidth = series.lineWidth + 1f,
                    lineType = PlotLineType.StartVertical,  // 阶梯式直方图
                    dashPattern = emptyList(),
                    fitResult = null,
                    label = "直方图 (${analysis.binning.tag})",
                )
            }
            "kde" -> {
                val (kdeXs, kdeYs) = PlotStats.kde(
                    data = data,
                    bandwidth = analysis.kdeBandwidth,
                    gridPoints = analysis.kdeGridPoints,
                )
                AnalysisOutput(
                    points = kdeXs.zip(kdeYs).toList(),
                    color = series.color,
                    lineWidth = series.lineWidth + 0.5f,
                    lineType = PlotLineType.Line,
                    dashPattern = emptyList(),
                    fitResult = null,
                    label = "KDE 核密度",
                )
            }
            "qq" -> {
                val (theoretical, empirical) = PlotStats.qqPlot(data, analysis.qqDistribution)
                AnalysisOutput(
                    points = theoretical.zip(empirical).toList(),
                    color = series.color,
                    lineWidth = 0f,  // 仅显示散点
                    lineType = PlotLineType.NoLine,
                    dashPattern = emptyList(),
                    fitResult = null,
                    label = "QQ 图 (${analysis.qqDistribution})",
                )
            }
            "box" -> {
                val stats = PlotStats.boxPlot(data)
                // 箱线图用阶梯式连线呈现：min → Q1 → Q1 → Q3 → Q3 → max
                val points = listOf(
                    stats.min to 0.0,
                    stats.q1 to 0.0,
                    stats.q1 to 1.0,
                    stats.q3 to 1.0,
                    stats.q3 to 0.0,
                    stats.max to 0.0,
                    stats.median to 0.5,
                )
                AnalysisOutput(
                    points = points,
                    color = series.color,
                    lineWidth = series.lineWidth + 1f,
                    lineType = PlotLineType.StartHorizontal,
                    dashPattern = emptyList(),
                    fitResult = null,
                    label = "箱线图",
                )
            }
            "describe" -> {
                // 描述统计：渲染为常数线（均值），用 fitResult 字段携带统计信息
                val desc = PlotStats.describe(data)
                val meanLine = listOf(
                    (xs.min()) to desc.mean,
                    (xs.max()) to desc.mean,
                )
                AnalysisOutput(
                    points = meanLine,
                    color = series.color,
                    lineWidth = series.lineWidth + 0.5f,
                    lineType = PlotLineType.Line,
                    dashPattern = listOf(16f, 4f),
                    fitResult = FitResult(
                        modelName = "描述统计",
                        paramNames = listOf("count", "mean", "median", "std", "var", "min", "max", "q1", "q3", "iqr", "skew", "kurt"),
                        params = doubleArrayOf(
                            desc.count.toDouble(), desc.mean, desc.median,
                            desc.stdDev, desc.variance, desc.min, desc.max,
                            desc.q1, desc.q3, desc.iqr, desc.skewness, desc.kurtosis,
                        ),
                        residuals = DoubleArray(0),
                        rSquared = 0.0,
                        adjustedRSquared = 0.0,
                        rmse = 0.0,
                        mae = 0.0,
                        aic = 0.0,
                        bic = 0.0,
                        iterations = 0,
                        converged = true,
                        message = "样本数=${desc.count}",
                    ),
                    label = "描述统计",
                )
            }
            else -> null
        }
    }
}

/**
 * 分析叠加的渲染数据。
 *
 * - [points] 为逻辑坐标点序列（渲染时再经 PlotScale 变换到屏幕）
 * - [fitResult] 仅拟合分析有值，用于 UI 显示系数与统计量
 */
data class AnalysisOutput(
    /** 渲染点序列（逻辑坐标） */
    val points: List<Pair<Double, Double>>,
    /** 曲线颜色（ARGB Long） */
    val color: Long,
    /** 线宽 */
    val lineWidth: Float,
    /** 连线类型 */
    val lineType: PlotLineType,
    /** 虚线模式（空=实线） */
    val dashPattern: List<Float>,
    /** 拟合结果（仅拟合分析有） */
    val fitResult: FitResult?,
    /** 显示标签 */
    val label: String,
)
