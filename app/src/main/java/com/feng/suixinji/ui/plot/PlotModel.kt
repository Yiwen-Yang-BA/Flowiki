package com.feng.suixinji.ui.plot

import org.json.JSONArray
import org.json.JSONObject

/**
 * 图表数据模型 — 基于 LabPlot (KDE) 源码结构，纯 Kotlin/Compose 重写。
 *
 * 枚举值与 LabPlot NSL (Native Science Library) 对齐：
 * - LineType ← XYCurve::LineType (src/backend/worksheet/plots/cartesian/XYCurve.h)
 * - SymbolStyle ← Symbol::Style (Symbol.h)
 * - HistogramNormalization ← Histogram::Normalization (Histogram.h)
 * - HistogramBinning ← Histogram::BinningMethod (Histogram.h)
 * - BarPlotType ← BarPlot::Type (BarPlot.h)
 * - FitModelCategory ← nsl_fit_model_category (nsl_fit.h)
 * - DftResultType ← nsl_dft_result_type (nsl_dft.h)
 * - WindowType ← nsl_sf_window_type (nsl_sf_window.h)
 * - FilterType/Form ← nsl_filter_type/form (nsl_filter.h)
 *
 * PlotElement 自带数据（列内嵌 JSON），行数上限 [MAX_PLOT_ROWS]。
 */

const val MAX_PLOT_ROWS = 5000

// ---------------------------------------------------------------------------
// 列类型 ← ColumnMode (Column.h)
// ---------------------------------------------------------------------------

enum class PlotColumnType(val tag: String) {
    Numeric("numeric"),    // ColumnMode::Double
    Integer("integer"),    // ColumnMode::Integer
    Text("text"),          // ColumnMode::Text
    DateTime("datetime"),  // ColumnMode::DateTime
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Numeric
    }
}

// ---------------------------------------------------------------------------
// 系列类型 ← XYCurve PlotType 预设 (Plot.h)
// ---------------------------------------------------------------------------

enum class PlotSeriesType(val tag: String) {
    Line("line"),
    LineHorizontalStep("line_hstep"),
    LineVerticalStep("line_vstep"),
    LineSpline("line_spline"),
    Scatter("scatter"),
    ScatterYError("scatter_yerr"),
    ScatterXYError("scatter_xyerr"),
    LineSymbol("line_symbol"),
    LineSymbol2("line_symbol_2"),
    LineSymbol3("line_symbol_3"),
    Formula("formula"),
    Histogram("histogram"),
    BoxPlot("box"),
    KDE("kde"),
    QQPlot("qq"),
    BarPlot("bar"),
    Lollipop("lollipop"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Line
    }
}

// ---------------------------------------------------------------------------
// 连线类型 ← XYCurve::LineType (XYCurve.h)
// ---------------------------------------------------------------------------

enum class PlotLineType(val tag: String) {
    NoLine("none"),
    Line("line"),
    StartHorizontal("start_h"),      // 水平阶梯
    StartVertical("start_v"),        // 垂直阶梯
    MidpointHorizontal("mid_h"),     // 中点水平阶梯
    MidpointVertical("mid_v"),       // 中点垂直阶梯
    Segments2("seg2"),               // 每2点一段
    Segments3("seg3"),               // 每3点一段
    SplineCubicNatural("spline_cubic"),     // 三次样条（自然）
    SplineCubicPeriodic("spline_cubic_p"),  // 三次样条（周期）
    SplineAkimaNatural("spline_akima"),     // Akima 样条（自然）
    SplineAkimaPeriodic("spline_akima_p"),  // Akima 样条（周期）
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Line
    }
}

// ---------------------------------------------------------------------------
// 标记形状 ← Symbol::Style (Symbol.h) — 选最常用的 10+ 种
// ---------------------------------------------------------------------------

enum class PlotMarker(val tag: String) {
    Circle("circle"),
    Square("square"),
    EquilateralTriangle("eq_triangle"),
    RightTriangle("right_triangle"),
    Diamond("diamond"),
    Plus("plus"),
    Cross("cross"),
    Star4("star4"),
    Star5("star5"),
    Pentagon("pentagon"),
    Hexagon("hexagon"),
    X("x"),
    Asterisk("asterisk"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Circle
    }
}

// ---------------------------------------------------------------------------
// 直方图归一化 ← Histogram::Normalization (Histogram.h)
// ---------------------------------------------------------------------------

enum class HistogramNormalization(val tag: String) {
    Count("count"),                    // n_i
    Probability("probability"),        // n_i / N
    CountDensity("count_density"),     // n_i / w_i
    ProbabilityDensity("prob_density"),// n_i / (N * w_i)
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Count
    }
}

// ---------------------------------------------------------------------------
// 直方图分箱 ← Histogram::BinningMethod (Histogram.h)
// ---------------------------------------------------------------------------

enum class HistogramBinning(val tag: String) {
    ByNumber("by_number"),   // 指定 bin 数量
    ByWidth("by_width"),     // 指定 bin 宽度
    SquareRoot("sqrt"),      // sqrt(N) bins
    Rice("rice"),            // 2*N^(1/3)
    Sturges("sturges"),      // ceil(log2(N))+1
    Doane("doane"),          // 1 + log2(N) + log2(1 + |skew|*sqrt((N-3)/((N+1)*(N-1))))
    Scott("scott"),          // 3.5*std*N^(-1/3) → bin width
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: ByNumber
    }
}

// ---------------------------------------------------------------------------
// 柱状图类型 ← BarPlot::Type (BarPlot.h)
// ---------------------------------------------------------------------------

enum class BarPlotType(val tag: String) {
    Grouped("grouped"),
    Stacked("stacked"),
    Stacked100Percent("stacked_100"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Grouped
    }
}

// ---------------------------------------------------------------------------
// 坐标轴尺度 ← RangeT::Scale (Range.h)
// ---------------------------------------------------------------------------

enum class PlotAxisScale(val tag: String) {
    Linear("linear"),
    Log10("log10"),
    Log2("log2"),
    Ln("ln"),
    Sqrt("sqrt"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Linear
    }
}

// ---------------------------------------------------------------------------
// 拟合模型类别 ← nsl_fit_model_category (nsl_fit.h)
// ---------------------------------------------------------------------------

enum class FitModelCategory(val tag: String) {
    Basic("basic"),           // nsl_fit_model_basic
    Peak("peak"),             // nsl_fit_model_peak
    Growth("growth"),         // nsl_fit_model_growth
    Distribution("dist"),     // nsl_fit_model_distribution
    Custom("custom"),         // nsl_fit_model_custom = 99
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Basic
    }
}

// 基础模型 ← nsl_fit_model_type_basic
enum class FitBasicModel(val tag: String, val equation: String) {
    Polynomial("poly", "c0 + c1*x + ... + cn*x^n"),
    Power("power", "a*x^b"),
    Exponential("exp", "a*exp(b*x)"),
    InverseExponential("inv_exp", "a*(1-exp(b*x)) + c"),
    Fourier("fourier", "a0 + a1*cos(w*x) + b1*sin(w*x)"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Polynomial
    }
}

// 峰值模型 ← nsl_fit_model_type_peak
enum class FitPeakModel(val tag: String, val equation: String) {
    Gaussian("gaussian", "a/sqrt(2*pi)/s * exp(-((x-mu)/s)^2/2)"),
    Lorentz("lorentz", "a/pi * s/(s^2+(x-mu)^2)"),
    Sech("sech", "a/pi/s * sech((x-mu)/s)"),
    Logistic("logistic", "a/4/s * sech((x-mu)/2/s)^2"),
    Voigt("voigt", "a*voigt(x-mu, s, g)"),
    PseudoVoigt1("pseudovoigt1", "a*pseudovoigt1(x-mu, eta, w)"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Gaussian
    }
}

// 增长模型 ← nsl_fit_model_type_growth
enum class FitGrowthModel(val tag: String, val equation: String) {
    Atan("atan", "a * atan((x-mu)/s)"),
    Tanh("tanh", "a * tanh((x-mu)/s)"),
    AlgebraicSigmoid("alg_sigmoid", "a * (x-mu)/s/sqrt(1+((x-mu)/s)^2)"),
    Sigmoid("sigmoid", "a/(1+exp(-k*(x-mu)))"),
    Erf("erf", "a/2 * erf((x-mu)/s/sqrt(2))"),
    Hill("hill", "a * x^n/(s^n + x^n)"),
    Gompertz("gompertz", "a*exp(-b*exp(-c*x))"),
    Gudermann("gudermann", "a * asin(tanh((x-mu)/s))"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Sigmoid
    }
}

// 权重类型 ← nsl_fit_weight_type
enum class FitWeightType(val tag: String) {
    No("no"),                    // w = 1
    Instrumental("instrumental"),// w = 1/σ²
    Direct("direct"),            // w = σ
    Inverse("inverse"),          // w = 1/σ
    Statistical("statistical"),  // w = 1/y (Poisson)
    StatisticalFit("stat_fit"),  // w = 1/Y (用拟合值)
    Relative("relative"),        // w = 1/y² (Variance)
    RelativeFit("rel_fit"),      // w = 1/Y² (用拟合值)
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: No
    }
}

// ---------------------------------------------------------------------------
// FFT 结果类型 ← nsl_dft_result_type (nsl_dft.h)
// ---------------------------------------------------------------------------

enum class DftResultType(val tag: String) {
    Magnitude("magnitude"),           // √(x²+y²)
    Amplitude("amplitude"),           // magnitude/n, i>0 时 ×2
    Real("real"),                     // x
    Imag("imag"),                     // y
    Power("power"),                   // (x²+y²)/n, i>0 时 ×2
    Phase("phase"),                   // -atan2(y,x)
    dB("db"),                         // 20·log10(amplitude)
    NormdB("norm_db"),                // dB - max(dB)
    SquareMagnitude("sq_mag"),        // x²+y²
    SquareAmplitude("sq_amp"),        // (x²+y²)/n², i>0 时 ×4
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Magnitude
    }
}

// ---------------------------------------------------------------------------
// 窗函数 ← nsl_sf_window_type (nsl_sf_window.h) — 15 种
// ---------------------------------------------------------------------------

enum class WindowType(val tag: String) {
    Uniform("uniform"),
    Triangle("triangle"),
    TriangleII("triangle2"),          // Bartlett
    TriangleIII("triangle3"),         // Parzen
    Welch("welch"),                   // Parabolic
    Hann("hann"),
    Hamming("hamming"),
    Blackman("blackman"),
    Nuttall("nuttall"),
    BlackmanNuttall("blackman_nuttall"),
    BlackmanHarris("blackman_harris"),
    FlatTop("flat_top"),
    Cosine("cosine"),
    BartlettHann("bartlett_hann"),
    Lanczos("lanczos"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Hann
    }
}

// ---------------------------------------------------------------------------
// FFT 滤波器 ← nsl_filter_type / nsl_filter_form (nsl_filter.h)
// ---------------------------------------------------------------------------

enum class FilterType(val tag: String) {
    LowPass("low_pass"),
    HighPass("high_pass"),
    BandPass("band_pass"),
    BandReject("band_reject"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: LowPass
    }
}

enum class FilterForm(val tag: String) {
    Ideal("ideal"),
    Butterworth("butterworth"),
    ChebyshevI("chebyshev1"),
    ChebyshevII("chebyshev2"),
    Legendre("legendre"),
    Bessel("bessel"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Ideal
    }
}

// ---------------------------------------------------------------------------
// 主题预设
// ---------------------------------------------------------------------------

enum class PlotThemeName(val tag: String) {
    Default("default"),
    Tufte("tufte"),
    Dark("dark"),
    Print("print"),
    ;

    companion object {
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag } ?: Default
    }
}

// ---------------------------------------------------------------------------
// 数据列 ← Column (Column.h)
// ---------------------------------------------------------------------------

data class PlotColumn(
    val name: String,
    val type: PlotColumnType = PlotColumnType.Numeric,
    val values: DoubleArray = DoubleArray(0),
    val textValues: List<String> = emptyList(),
) {
    val rowCount: Int get() = if (type == PlotColumnType.Numeric) values.size else textValues.size

    fun numericValues(): DoubleArray = if (type == PlotColumnType.Numeric) values else DoubleArray(0)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlotColumn) return false
        return name == other.name && type == other.type && values.contentEquals(other.values) && textValues == other.textValues
    }

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + values.contentHashCode()
        result = 31 * result + textValues.hashCode()
        return result
    }
}

// ---------------------------------------------------------------------------
// 坐标轴 ← Range + Axis
// ---------------------------------------------------------------------------

data class PlotAxis(
    val label: String = "",
    val min: Double? = null,   // null = 自动
    val max: Double? = null,
    val scale: PlotAxisScale = PlotAxisScale.Linear,
    val log: Boolean = false,  // 兼容旧 JSON
)

// ---------------------------------------------------------------------------
// 系列 ← XYCurve (XYCurve.h)
// ---------------------------------------------------------------------------

data class PlotSeries(
    val name: String,
    val xColumnName: String = "",
    val yColumnName: String = "",
    val type: PlotSeriesType = PlotSeriesType.Line,
    val color: Long = 0xFF1A73E8,
    val visible: Boolean = true,
    val lineWidth: Float = 2f,
    val lineType: PlotLineType = PlotLineType.Line,
    val marker: PlotMarker = PlotMarker.Circle,
    val markerSize: Float = 5f,
    val markerRotation: Float = 0f,
    val markerStrokeWidth: Float = 1.5f,
    val fillMarker: Boolean = false,
    val showMarker: Boolean = false,
    val dashPattern: List<Float> = emptyList(),  // 虚线模式（[实线长,空白长,...]）
    val expression: String = "",         // 函数系列表达式
    val errorColumnName: String = "",    // 误差棒列
    val group: String = "",              // 柱状图分组
    /** 直方图配置（仅 type=Histogram） */
    val histNormalization: HistogramNormalization = HistogramNormalization.Count,
    val histBinning: HistogramBinning = HistogramBinning.ByNumber,
    val histBinCount: Int = 10,
    val histBinWidth: Double = 0.0,
    /** 柱状图配置（仅 type=BarPlot） */
    val barType: BarPlotType = BarPlotType.Grouped,
    val barWidthFactor: Double = 0.8,
)

// ---------------------------------------------------------------------------
// 分析叠加 — 只存参数，渲染时现算
// ---------------------------------------------------------------------------

sealed interface PlotAnalysis {
    val id: String
    val targetSeriesName: String

    /** 多项式回归：阶数 1-9 ← nsl_fit_model_polynomial */
    data class PolynomialFit(
        override val id: String,
        override val targetSeriesName: String,
        val degree: Int = 2,
    ) : PlotAnalysis

    /** 非线性拟合 ← nsl_fit_model_category */
    data class NonlinearFit(
        override val id: String,
        override val targetSeriesName: String,
        val category: FitModelCategory = FitModelCategory.Peak,
        val modelTag: String = "gaussian",
        val initialParams: String = "",
        val expression: String = "",
        val weightType: FitWeightType = FitWeightType.No,
        val maxIterations: Int = 500,
        val eps: Double = 1e-4,
    ) : PlotAnalysis

    /** 平滑 ← nsl_smooth_type */
    data class Smoothing(
        override val id: String,
        override val targetSeriesName: String,
        val method: String = "moving_average",  // moving_average / savitzky_golay / percentile / lowess
        val windowSize: Int = 5,
        val weightType: String = "uniform",      // uniform/triangular/binomial/parabolic/quartic/triweight/tricube/cosine
        val padMode: String = "nearest",          // none/mirror/nearest/constant/periodic
        val percentile: Double = 0.5,
        val sgOrder: Int = 3,
    ) : PlotAnalysis

    /** 数值微积分 ← nsl_diff / nsl_int */
    data class Calculus(
        override val id: String,
        override val targetSeriesName: String,
        val operation: String = "derivative",  // derivative / integral
        val order: Int = 1,                     // 微分阶 1-6；积分方法 0=rect 1=trap 2=simpson 3=simpson38
        val derivAccuracy: Int = 2,             // 微分精度阶：2 或 4
    ) : PlotAnalysis

    /** 插值 ← nsl_interp_type */
    data class Interpolation(
        override val id: String,
        override val targetSeriesName: String,
        val method: String = "spline",  // linear/cspline/akima/pchip/steffen
        val resolution: Int = 100,
    ) : PlotAnalysis

    /** FFT / 信号处理 ← nsl_dft / nsl_hilbert / nsl_corr / nsl_conv */
    data class SignalProcessing(
        override val id: String,
        override val targetSeriesName: String,
        val operation: String = "fft",    // fft / hilbert / autocorrelation / crosscorrelation / convolution
        val window: WindowType = WindowType.Hann,
        val resultType: DftResultType = DftResultType.Magnitude,
        val twoSided: Boolean = false,
    ) : PlotAnalysis

    /** FFT 滤波 ← nsl_filter */
    data class FFTFilter(
        override val id: String,
        override val targetSeriesName: String,
        val filterType: FilterType = FilterType.LowPass,
        val filterForm: FilterForm = FilterForm.Ideal,
        val order: Int = 2,
        val cutoff: Double = 0.0,      // 截止频率/索引/分数
        val bandwidth: Double = 0.0,   // 带通/带阻带宽
    ) : PlotAnalysis

    /** 基线校正 ← nsl_baseline (arPLS) */
    data class BaselineCorrection(
        override val id: String,
        override val targetSeriesName: String,
        val method: String = "arpls",   // arpls / minimum / maximum / mean / median / endpoints / linreg
        val arplsSmoothness: Int = 6,   // lambda = smoothness^10
        val arplsTerminationRatio: Double = 0.1,  // p
        val arplsIterations: Int = 10,
    ) : PlotAnalysis

    /** 数据约简 ← nsl_geom_linesim */
    data class DataReduction(
        override val id: String,
        override val targetSeriesName: String,
        val method: String = "douglas_peucker",  // douglas_peucker / visvalingam_whyatt / nthpoint / reumann_witkam
        val tolerance: Double = 0.0,
        val targetPointCount: Int = 0,
    ) : PlotAnalysis

    /** 统计分析 ← nsl_stats / Histogram / KDE / QQ
     *  M6 新增：直方图、KDE、QQ 图、箱线图、分布检验 */
    data class Statistics(
        override val id: String,
        override val targetSeriesName: String,
        val operation: String = "histogram",  // histogram / kde / qq / box / describe
        val binning: HistogramBinning = HistogramBinning.SquareRoot,
        val binCount: Int = 0,
        val binWidth: Double = 0.0,
        val normalization: HistogramNormalization = HistogramNormalization.Count,
        val kdeBandwidth: Double = 0.0,
        val kdeGridPoints: Int = 200,
        val qqDistribution: String = "normal",  // normal / exponential / uniform
        val qqSeriesName: String = "",  // QQ 第二系列（空=用同一系列的 y）
    ) : PlotAnalysis
}

// ---------------------------------------------------------------------------
// 图表完整内容
// ---------------------------------------------------------------------------

data class PlotContent(
    val title: String = "",
    val subtitle: String = "",
    val xAxis: PlotAxis = PlotAxis("x"),
    val yAxis: PlotAxis = PlotAxis("y"),
    val series: List<PlotSeries> = emptyList(),
    val columns: List<PlotColumn> = emptyList(),
    val analyses: List<PlotAnalysis> = emptyList(),
    val theme: PlotThemeName = PlotThemeName.Default,
) {
    fun columnByName(name: String): PlotColumn? = columns.firstOrNull { it.name == name }
    fun rowCount(): Int = columns.maxOfOrNull { it.rowCount } ?: 0
}

// ---------------------------------------------------------------------------
// JSON 编解码 — PlotElement 的 payload 就是 encodePlotContent 的结果字符串
// ---------------------------------------------------------------------------

fun encodePlotContent(content: PlotContent): String = encodePlotContentJson(content).toString()

fun encodePlotContentJson(content: PlotContent): JSONObject = JSONObject().apply {
    put("title", content.title)
    put("subtitle", content.subtitle)
    put("x_axis", JSONObject().apply {
        put("label", content.xAxis.label)
        put("min", content.xAxis.min ?: JSONObject.NULL)
        put("max", content.xAxis.max ?: JSONObject.NULL)
        put("scale", content.xAxis.scale.tag)
        put("log", content.xAxis.log)
    })
    put("y_axis", JSONObject().apply {
        put("label", content.yAxis.label)
        put("min", content.yAxis.min ?: JSONObject.NULL)
        put("max", content.yAxis.max ?: JSONObject.NULL)
        put("scale", content.yAxis.scale.tag)
        put("log", content.yAxis.log)
    })
    put("series", JSONArray().apply {
        content.series.forEach { s ->
            put(JSONObject().apply {
                put("name", s.name)
                put("x_col", s.xColumnName)
                put("y_col", s.yColumnName)
                put("type", s.type.tag)
                put("color", s.color)
                put("visible", s.visible)
                put("line_width", s.lineWidth)
                put("line_type", s.lineType.tag)
                put("marker", s.marker.tag)
                put("marker_size", s.markerSize)
                put("marker_rotation", s.markerRotation)
                put("marker_stroke_width", s.markerStrokeWidth)
                put("fill_marker", s.fillMarker)
                put("show_marker", s.showMarker)
                put("dash_pattern", JSONArray(s.dashPattern))
                put("expression", s.expression)
                put("error_col", s.errorColumnName)
                put("group", s.group)
                put("hist_norm", s.histNormalization.tag)
                put("hist_bin", s.histBinning.tag)
                put("hist_bin_count", s.histBinCount)
                put("hist_bin_width", s.histBinWidth)
                put("bar_type", s.barType.tag)
                put("bar_width", s.barWidthFactor)
            })
        }
    })
    put("columns", JSONArray().apply {
        content.columns.forEach { col ->
            put(JSONObject().apply {
                put("name", col.name)
                put("type", col.type.tag)
                when (col.type) {
                    PlotColumnType.Numeric, PlotColumnType.Integer -> {
                        put("values", JSONArray().apply { col.values.forEach { put(it) } })
                    }
                    PlotColumnType.Text, PlotColumnType.DateTime -> {
                        put("text_values", JSONArray().apply { col.textValues.forEach { put(it) } })
                    }
                }
            })
        }
    })
    put("analyses", JSONArray().apply {
        content.analyses.forEach { a -> put(encodeAnalysis(a)) }
    })
    put("theme", content.theme.tag)
}

fun decodePlotContent(json: String): PlotContent =
    runCatching { decodePlotContentJson(JSONObject(json)) }.getOrDefault(PlotContent())

fun decodePlotContentJson(json: JSONObject): PlotContent = PlotContent(
    title = json.optString("title"),
    subtitle = json.optString("subtitle"),
    xAxis = json.optJSONObject("x_axis")?.let { decodeAxis(it) } ?: PlotAxis("x"),
    yAxis = json.optJSONObject("y_axis")?.let { decodeAxis(it) } ?: PlotAxis("y"),
    series = json.optJSONArray("series")?.let { arr ->
        List(arr.length()) { i -> decodeSeries(arr.getJSONObject(i)) }
    } ?: emptyList(),
    columns = json.optJSONArray("columns")?.let { arr ->
        List(arr.length()) { i -> decodeColumn(arr.getJSONObject(i)) }
    } ?: emptyList(),
    analyses = json.optJSONArray("analyses")?.let { arr ->
        List(arr.length()) { i -> decodeAnalysis(arr.getJSONObject(i)) }
    } ?: emptyList(),
    theme = PlotThemeName.fromTag(json.optString("theme", "default")),
)

private fun decodeAxis(json: JSONObject) = PlotAxis(
    label = json.optString("label"),
    min = if (json.isNull("min")) null else json.optDouble("min", Double.NaN).takeIf { it.isFinite() },
    max = if (json.isNull("max")) null else json.optDouble("max", Double.NaN).takeIf { it.isFinite() },
    scale = PlotAxisScale.fromTag(json.optString("scale", "linear")),
    log = json.optBoolean("log"),
)

private fun decodeSeries(json: JSONObject) = PlotSeries(
    name = json.optString("name"),
    xColumnName = json.optString("x_col"),
    yColumnName = json.optString("y_col"),
    type = PlotSeriesType.fromTag(json.optString("type", "line")),
    color = json.optLong("color", 0xFF1A73E8),
    visible = json.optBoolean("visible", true),
    lineWidth = json.optDouble("line_width", 2.0).toFloat(),
    lineType = PlotLineType.fromTag(json.optString("line_type", "line")),
    marker = PlotMarker.fromTag(json.optString("marker", "circle")),
    markerSize = json.optDouble("marker_size", 5.0).toFloat(),
    markerRotation = json.optDouble("marker_rotation", 0.0).toFloat(),
    markerStrokeWidth = json.optDouble("marker_stroke_width", 1.5).toFloat(),
    fillMarker = json.optBoolean("fill_marker", false),
    showMarker = json.optBoolean("show_marker", false),
    dashPattern = (json.optJSONArray("dash_pattern") ?: JSONArray()).let { arr ->
        List(arr.length()) { arr.optDouble(it, 0.0).toFloat() }
    },
    expression = json.optString("expression"),
    errorColumnName = json.optString("error_col"),
    group = json.optString("group"),
    histNormalization = HistogramNormalization.fromTag(json.optString("hist_norm", "count")),
    histBinning = HistogramBinning.fromTag(json.optString("hist_bin", "by_number")),
    histBinCount = json.optInt("hist_bin_count", 10),
    histBinWidth = json.optDouble("hist_bin_width", 0.0),
    barType = BarPlotType.fromTag(json.optString("bar_type", "grouped")),
    barWidthFactor = json.optDouble("bar_width", 0.8),
)

private fun decodeColumn(json: JSONObject): PlotColumn {
    val type = PlotColumnType.fromTag(json.optString("type", "numeric"))
    val name = json.optString("name")
    return when (type) {
        PlotColumnType.Numeric, PlotColumnType.Integer -> {
            val arr = json.optJSONArray("values") ?: JSONArray()
            PlotColumn(name, type, DoubleArray(arr.length()) { arr.optDouble(it, Double.NaN) })
        }
        PlotColumnType.Text, PlotColumnType.DateTime -> {
            val arr = json.optJSONArray("text_values") ?: JSONArray()
            PlotColumn(name, type, textValues = List(arr.length()) { arr.optString(it) })
        }
    }
}

private fun encodeAnalysis(a: PlotAnalysis): JSONObject = JSONObject().apply {
    put("id", a.id)
    put("target", a.targetSeriesName)
    when (a) {
        is PlotAnalysis.PolynomialFit -> {
            put("kind", "poly_fit"); put("degree", a.degree)
        }
        is PlotAnalysis.NonlinearFit -> {
            put("kind", "nl_fit")
            put("category", a.category.tag); put("model", a.modelTag)
            put("initial", a.initialParams); put("expression", a.expression)
            put("weight", a.weightType.tag); put("max_iter", a.maxIterations); put("eps", a.eps)
        }
        is PlotAnalysis.Smoothing -> {
            put("kind", "smoothing")
            put("method", a.method); put("window", a.windowSize)
            put("weight", a.weightType); put("pad", a.padMode)
            put("percentile", a.percentile); put("sg_order", a.sgOrder)
        }
        is PlotAnalysis.Calculus -> {
            put("kind", "calculus")
            put("op", a.operation); put("order", a.order); put("accuracy", a.derivAccuracy)
        }
        is PlotAnalysis.Interpolation -> {
            put("kind", "interp")
            put("method", a.method); put("resolution", a.resolution)
        }
        is PlotAnalysis.SignalProcessing -> {
            put("kind", "signal")
            put("op", a.operation); put("window", a.window.tag)
            put("result", a.resultType.tag); put("two_sided", a.twoSided)
        }
        is PlotAnalysis.FFTFilter -> {
            put("kind", "fft_filter")
            put("filter_type", a.filterType.tag); put("filter_form", a.filterForm.tag)
            put("order", a.order); put("cutoff", a.cutoff); put("bandwidth", a.bandwidth)
        }
        is PlotAnalysis.BaselineCorrection -> {
            put("kind", "baseline")
            put("method", a.method); put("smoothness", a.arplsSmoothness)
            put("ratio", a.arplsTerminationRatio); put("iterations", a.arplsIterations)
        }
        is PlotAnalysis.DataReduction -> {
            put("kind", "reduction")
            put("method", a.method); put("tol", a.tolerance); put("target_count", a.targetPointCount)
        }
        is PlotAnalysis.Statistics -> {
            put("kind", "statistics")
            put("op", a.operation)
            put("binning", a.binning.tag)
            put("bin_count", a.binCount)
            put("bin_width", a.binWidth)
            put("norm", a.normalization.tag)
            put("kde_bw", a.kdeBandwidth)
            put("kde_grid", a.kdeGridPoints)
            put("qq_dist", a.qqDistribution)
            put("qq_series", a.qqSeriesName)
        }
    }
}

private fun decodeAnalysis(json: JSONObject): PlotAnalysis {
    val id = json.optString("id")
    val target = json.optString("target")
    return when (json.optString("kind")) {
        "poly_fit" -> PlotAnalysis.PolynomialFit(id, target, json.optInt("degree", 2))
        "nl_fit" -> PlotAnalysis.NonlinearFit(
            id, target,
            FitModelCategory.fromTag(json.optString("category", "peak")),
            json.optString("model", "gaussian"),
            json.optString("initial"), json.optString("expression"),
            FitWeightType.fromTag(json.optString("weight", "no")),
            json.optInt("max_iter", 500), json.optDouble("eps", 1e-4),
        )
        "smoothing" -> PlotAnalysis.Smoothing(
            id, target, json.optString("method", "moving_average"),
            json.optInt("window", 5), json.optString("weight", "uniform"),
            json.optString("pad", "nearest"), json.optDouble("percentile", 0.5),
            json.optInt("sg_order", 3),
        )
        "calculus" -> PlotAnalysis.Calculus(id, target, json.optString("op", "derivative"), json.optInt("order", 1), json.optInt("accuracy", 2))
        "interp" -> PlotAnalysis.Interpolation(id, target, json.optString("method", "spline"), json.optInt("resolution", 100))
        "signal" -> PlotAnalysis.SignalProcessing(
            id, target, json.optString("op", "fft"),
            WindowType.fromTag(json.optString("window", "hann")),
            DftResultType.fromTag(json.optString("result", "magnitude")),
            json.optBoolean("two_sided", false),
        )
        "fft_filter" -> PlotAnalysis.FFTFilter(
            id, target,
            FilterType.fromTag(json.optString("filter_type", "low_pass")),
            FilterForm.fromTag(json.optString("filter_form", "ideal")),
            json.optInt("order", 2), json.optDouble("cutoff", 0.0), json.optDouble("bandwidth", 0.0),
        )
        "baseline" -> PlotAnalysis.BaselineCorrection(
            id, target, json.optString("method", "arpls"),
            json.optInt("smoothness", 6), json.optDouble("ratio", 0.1), json.optInt("iterations", 10),
        )
        "reduction" -> PlotAnalysis.DataReduction(
            id, target, json.optString("method", "douglas_peucker"),
            json.optDouble("tol", 0.0), json.optInt("target_count", 0),
        )
        "statistics" -> PlotAnalysis.Statistics(
            id, target,
            operation = json.optString("op", "histogram"),
            binning = HistogramBinning.fromTag(json.optString("binning", "sqrt")),
            binCount = json.optInt("bin_count", 0),
            binWidth = json.optDouble("bin_width", 0.0),
            normalization = HistogramNormalization.fromTag(json.optString("norm", "count")),
            kdeBandwidth = json.optDouble("kde_bw", 0.0),
            kdeGridPoints = json.optInt("kde_grid", 200),
            qqDistribution = json.optString("qq_dist", "normal"),
            qqSeriesName = json.optString("qq_series", ""),
        )
        else -> PlotAnalysis.PolynomialFit(id, target, 1)
    }
}
