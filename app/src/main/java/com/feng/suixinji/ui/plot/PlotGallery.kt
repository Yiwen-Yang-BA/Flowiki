package com.feng.suixinji.ui.plot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import kotlin.math.*

/**
 * 素材广场 — 预设图表模板库（M3 Expressive）。
 *
 * 用户在画布插入菜单或编辑器入口点开「图表素材」，浏览分类模板，
 * 点击即插入到当前文档。模板覆盖：
 * - 基础：折线/散点/柱状/直方图
 * - 函数：正弦/余弦/抛物线/高斯/衰减振荡/sigmoid
 * - 统计：正态分布/QQ 图
 * - 科学：FFT 频谱/双曲正切
 *
 * 每个模板用 [PlotEngine] 渲染缩略图，所见即所得。
 * 模板返回 [PlotContent]，由调用方包装成 [com.feng.suixinji.ui.editor.PlotElement] 插入画布。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlotGallery(
    onDismiss: () -> Unit,
    onSelect: (PlotContent) -> Unit,
    onBlank: () -> Unit = {},
    onDigitize: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    val categories = PlotTemplateCategory.entries
    val current = categories[categoryIndex]
    val templates = remember(current) { ALL_TEMPLATES.filter { it.category == current } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("图表素材广场", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                // 图像数字化（从图片取数据点）与空白图表都属于"图表"能力，入口收拢在广场里
                TextButton(onClick = onDigitize) { Text("图像数字化") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onBlank) { Text("空白图表") }
            }
            // 分类 chip 行（分类多，允许横向滚动，避免被挤出屏幕）
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                categories.forEachIndexed { i, cat ->
                    FilterChip(
                        selected = i == categoryIndex,
                        onClick = { categoryIndex = i },
                        label = { Text(cat.label) },
                    )
                }
            }
            // 模板网格
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.heightIn(min = 300.dp, max = 600.dp),
            ) {
                items(templates, key = { it.name }) { tpl ->
                    TemplateCard(tpl) { onSelect(tpl.content) }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(template: PlotTemplate, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // 缩略图：用 PlotEngine 真实渲染
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.4f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val canvasRect = Rect(0f, 0f, size.width, size.height)
                    val ctx = PlotEngine.buildContext(template.content, canvasRect, padding = 16f)
                    with(PlotEngine) { render(template.content, ctx) }
                }
            }
            Text(
                template.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            Text(
                template.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                minLines = 1,
            )
        }
    }
}

// ===========================================================================
// 模板数据
// ===========================================================================

enum class PlotTemplateCategory(val label: String) {
    Basic("基础"),
    Function("函数"),
    Math("数学"),
    Signal("信号"),
    Physics("物理"),
    Statistics("统计"),
    Science("科学"),
    Engineering("工程"),
    Finance("金融"),
    MultiVar("多维"),
}

data class PlotTemplate(
    val name: String,
    val description: String,
    val category: PlotTemplateCategory,
    val content: PlotContent,
)

private val ALL_TEMPLATES: List<PlotTemplate> = listOf(
    // ---- 基础 ----
    PlotTemplate(
        name = "折线图",
        description = "默认线图，y 随 x 单调递增",
        category = PlotTemplateCategory.Basic,
        content = lineTemplate(),
    ),
    PlotTemplate(
        name = "散点图",
        description = "纯散点，观测数据分布",
        category = PlotTemplateCategory.Basic,
        content = scatterTemplate(),
    ),
    PlotTemplate(
        name = "线+标记",
        description = "折线带数据点标记",
        category = PlotTemplateCategory.Basic,
        content = lineSymbolTemplate(),
    ),
    PlotTemplate(
        name = "阶梯图",
        description = "水平阶梯，离散事件",
        category = PlotTemplateCategory.Basic,
        content = stepTemplate(),
    ),
    // ---- 函数 ----
    PlotTemplate(
        name = "正弦波",
        description = "y = sin(x)，0 ≤ x ≤ 4π",
        category = PlotTemplateCategory.Function,
        content = sineTemplate(),
    ),
    PlotTemplate(
        name = "抛物线",
        description = "y = x²，-3 ≤ x ≤ 3",
        category = PlotTemplateCategory.Function,
        content = parabolaTemplate(),
    ),
    PlotTemplate(
        name = "高斯曲线",
        description = "标准正态分布 PDF",
        category = PlotTemplateCategory.Function,
        content = gaussianTemplate(),
    ),
    PlotTemplate(
        name = "衰减振荡",
        description = "y = e^(-x/3) · sin(2x)",
        category = PlotTemplateCategory.Function,
        content = dampedOscTemplate(),
    ),
    PlotTemplate(
        name = "Sigmoid",
        description = "y = 1/(1+e^(-x))",
        category = PlotTemplateCategory.Function,
        content = sigmoidTemplate(),
    ),
    // ---- 统计 ----
    PlotTemplate(
        name = "正态分布直方图",
        description = "N=500 正态采样分箱",
        category = PlotTemplateCategory.Statistics,
        content = normalHistTemplate(),
    ),
    PlotTemplate(
        name = "对数尺度",
        description = "log10 Y 轴，指数增长",
        category = PlotTemplateCategory.Statistics,
        content = logScaleTemplate(),
    ),
    // ---- 科学 ----
    PlotTemplate(
        name = "双曲正切",
        description = "y = tanh(x)",
        category = PlotTemplateCategory.Science,
        content = tanhTemplate(),
    ),
    PlotTemplate(
        name = "Lissajous",
        description = "利萨如图形 3:2",
        category = PlotTemplateCategory.Science,
        content = lissajousTemplate(),
    ),
    // ---- 分析叠加（M3 回归分析演示）----
    PlotTemplate(
        name = "多项式拟合",
        description = "带噪声抛物线 + 2 次多项式回归",
        category = PlotTemplateCategory.Science,
        content = polyFitTemplate(),
    ),
    PlotTemplate(
        name = "高斯峰拟合",
        description = "带噪声高斯 + Levenberg-Marquardt 拟合",
        category = PlotTemplateCategory.Science,
        content = gaussianFitTemplate(),
    ),
    PlotTemplate(
        name = "数据平滑",
        description = "带噪声正弦 + 移动平均平滑",
        category = PlotTemplateCategory.Science,
        content = smoothingTemplate(),
    ),
    // ---- M7 扩充：工程类 ----
    PlotTemplate(
        name = "极坐标图",
        description = "心形线 r = 1 + cos(θ)",
        category = PlotTemplateCategory.Engineering,
        content = polarCardioidTemplate(),
    ),
    PlotTemplate(
        name = "玫瑰图",
        description = "三叶玫瑰 r = sin(3θ)",
        category = PlotTemplateCategory.Engineering,
        content = polarRoseTemplate(),
    ),
    PlotTemplate(
        name = "矢量场图",
        description = "二维向量场 (-y, x)/r",
        category = PlotTemplateCategory.Engineering,
        content = vectorFieldTemplate(),
    ),
    PlotTemplate(
        name = "瀑布图",
        description = "多光谱按偏移叠加",
        category = PlotTemplateCategory.Engineering,
        content = waterfallTemplate(),
    ),
    PlotTemplate(
        name = "Smith 圆图",
        description = "RF 阻抗圆图（等电阻/等电抗圆）",
        category = PlotTemplateCategory.Engineering,
        content = smithChartTemplate(),
    ),
    PlotTemplate(
        name = "三元图",
        description = "三组分相图（合金成分）",
        category = PlotTemplateCategory.Engineering,
        content = ternaryTemplate(),
    ),
    // ---- M7 扩充：金融类 ----
    PlotTemplate(
        name = "烛台图",
        description = "K 线 OHLC（5 日走势）",
        category = PlotTemplateCategory.Finance,
        content = candlestickTemplate(),
    ),
    PlotTemplate(
        name = "双纵轴图",
        description = "温度 vs 湿度双 Y 轴",
        category = PlotTemplateCategory.Finance,
        content = dualYAxisTemplate(),
    ),
    PlotTemplate(
        name = "帕累托图",
        description = "缺陷原因 80/20 分析",
        category = PlotTemplateCategory.Finance,
        content = paretoTemplate(),
    ),
    PlotTemplate(
        name = "洛伦兹曲线",
        description = "收入不平等 + 基尼系数",
        category = PlotTemplateCategory.Finance,
        content = lorenzTemplate(),
    ),
    // ---- M7 扩充：统计类 ----
    PlotTemplate(
        name = "误差棒图",
        description = "测量值 ± 标准差",
        category = PlotTemplateCategory.Statistics,
        content = errorBarTemplate(),
    ),
    PlotTemplate(
        name = "箱线图",
        description = "三组样本分布对比",
        category = PlotTemplateCategory.Statistics,
        content = boxPlotTemplate(),
    ),
    PlotTemplate(
        name = "KDE 核密度",
        description = "双峰分布核密度估计",
        category = PlotTemplateCategory.Statistics,
        content = kdeTemplate(),
    ),
    PlotTemplate(
        name = "QQ 正态图",
        description = "样本 vs 标准正态分位数",
        category = PlotTemplateCategory.Statistics,
        content = qqNormalTemplate(),
    ),
    PlotTemplate(
        name = "ROC 曲线",
        description = "分类器 TPR vs FPR + AUC",
        category = PlotTemplateCategory.Statistics,
        content = rocCurveTemplate(),
    ),
    PlotTemplate(
        name = "Kaplan-Meier",
        description = "生存曲线 + 删失标记",
        category = PlotTemplateCategory.Statistics,
        content = kaplanMeierTemplate(),
    ),
    // ---- M7 扩充：多维类 ----
    PlotTemplate(
        name = "气泡图",
        description = "三维关系：x, y, size",
        category = PlotTemplateCategory.MultiVar,
        content = bubbleTemplate(),
    ),
    PlotTemplate(
        name = "雷达图",
        description = "6 维性能对比",
        category = PlotTemplateCategory.MultiVar,
        content = radarTemplate(),
    ),
    PlotTemplate(
        name = "平行坐标",
        description = "5 维多变量探索",
        category = PlotTemplateCategory.MultiVar,
        content = parallelCoordsTemplate(),
    ),
    PlotTemplate(
        name = "堆叠面积图",
        description = "三类别累积占比",
        category = PlotTemplateCategory.MultiVar,
        content = stackedAreaTemplate(),
    ),
    PlotTemplate(
        name = "热力图",
        description = "8×8 矩阵 colormap",
        category = PlotTemplateCategory.MultiVar,
        content = heatmapTemplate(),
    ),
    PlotTemplate(
        name = "饼图",
        description = "5 类别占比",
        category = PlotTemplateCategory.MultiVar,
        content = pieTemplate(),
    ),
    // ---- M7+ 扩充：数学曲线类（参考 LabPlot/Origin 函数图）----
    PlotTemplate(
        name = "对数螺旋",
        description = "r = a·e^(b·θ)，鹦鹉螺壳形",
        category = PlotTemplateCategory.Math,
        content = logSpiralTemplate(),
    ),
    PlotTemplate(
        name = "阿基米德螺线",
        description = "r = a·θ，等距螺旋",
        category = PlotTemplateCategory.Math,
        content = archimedeanSpiralTemplate(),
    ),
    PlotTemplate(
        name = "摆线",
        description = "x = r(t-sin t), y = r(1-cos t)",
        category = PlotTemplateCategory.Math,
        content = cycloidTemplate(),
    ),
    PlotTemplate(
        name = "双曲线",
        description = "x²/a² - y²/b² = 1",
        category = PlotTemplateCategory.Math,
        content = hyperbolaTemplate(),
    ),
    PlotTemplate(
        name = "椭圆",
        description = "参数方程 x=acost, y=bsint",
        category = PlotTemplateCategory.Math,
        content = ellipseTemplate(),
    ),
    PlotTemplate(
        name = "星形线",
        description = "x = cos³t, y = sin³t",
        category = PlotTemplateCategory.Math,
        content = astroidTemplate(),
    ),
    PlotTemplate(
        name = "心形线（笛卡尔）",
        description = "x⁴+y⁴ = a(x²+y²) 心形",
        category = PlotTemplateCategory.Math,
        content = cardioidCartesianTemplate(),
    ),
    // ---- M7+ 扩充：信号类（参考 LabPlot NSL DFT 演示）----
    PlotTemplate(
        name = "方波",
        description = "Fourier 级数前 7 项叠加",
        category = PlotTemplateCategory.Signal,
        content = squareWaveTemplate(),
    ),
    PlotTemplate(
        name = "锯齿波",
        description = "Fourier 级数前 10 项叠加",
        category = PlotTemplateCategory.Signal,
        content = sawtoothWaveTemplate(),
    ),
    PlotTemplate(
        name = "AM 调制",
        description = "(1 + 0.5cos(ωm·t))·cos(ωc·t)",
        category = PlotTemplateCategory.Signal,
        content = amModulationTemplate(),
    ),
    PlotTemplate(
        name = "FM 调制",
        description = "cos(ωc·t + β·sin(ωm·t))",
        category = PlotTemplateCategory.Signal,
        content = fmModulationTemplate(),
    ),
    PlotTemplate(
        name = "Chirp 扫频",
        description = "f(t) = f0 + k·t 线性扫频",
        category = PlotTemplateCategory.Signal,
        content = chirpTemplate(),
    ),
    PlotTemplate(
        name = "谐波叠加",
        description = "基波 + 2/3/4 次谐波",
        category = PlotTemplateCategory.Signal,
        content = harmonicsTemplate(),
    ),
    PlotTemplate(
        name = "高斯白噪声",
        description = "N=200 时域采样",
        category = PlotTemplateCategory.Signal,
        content = whiteNoiseTemplate(),
    ),
    // ---- M7+ 扩充：物理类（参考 Origin 物理实验模板）----
    PlotTemplate(
        name = "阻尼振动",
        description = "A·e^(-γt)·cos(ωt) + 包络",
        category = PlotTemplateCategory.Physics,
        content = dampedVibrationTemplate(),
    ),
    PlotTemplate(
        name = "共振曲线",
        description = "幅频响应 A(ω) = 1/√((ω0²-ω²)²+(2γω)²)",
        category = PlotTemplateCategory.Physics,
        content = resonanceTemplate(),
    ),
    PlotTemplate(
        name = "抛体运动",
        description = "45° 抛射轨迹 + 落地点",
        category = PlotTemplateCategory.Physics,
        content = projectileTemplate(),
    ),
    PlotTemplate(
        name = "Lennard-Jones 势",
        description = "U(r) = 4ε[(σ/r)¹² - (σ/r)⁶]",
        category = PlotTemplateCategory.Physics,
        content = lennardJonesTemplate(),
    ),
    PlotTemplate(
        name = "简谐运动",
        description = "位移/速度/加速度三曲线",
        category = PlotTemplateCategory.Physics,
        content = shmTemplate(),
    ),
    PlotTemplate(
        name = "牛顿冷却",
        description = "T(t) = T_env + (T0-T_env)·e^(-kt)",
        category = PlotTemplateCategory.Physics,
        content = newtonCoolingTemplate(),
    ),
    // ---- M7+ 扩充：工程类 ----
    PlotTemplate(
        name = "奈奎斯特图",
        description = "一阶系统频响极坐标",
        category = PlotTemplateCategory.Engineering,
        content = nyquistTemplate(),
    ),
    PlotTemplate(
        name = "波德图",
        description = "幅频 + 相频双对数",
        category = PlotTemplateCategory.Engineering,
        content = bodeTemplate(),
    ),
    PlotTemplate(
        name = "阶跃响应",
        description = "一阶 vs 二阶系统对比",
        category = PlotTemplateCategory.Engineering,
        content = stepResponseTemplate(),
    ),
    PlotTemplate(
        name = "磁滞回线",
        description = "B-H 铁磁材料磁化曲线",
        category = PlotTemplateCategory.Engineering,
        content = hysteresisTemplate(),
    ),
    // ---- M7+ 扩充：统计类 ----
    PlotTemplate(
        name = "Weibull 分布",
        description = "可靠度分析 PDF（k=2, λ=1）",
        category = PlotTemplateCategory.Statistics,
        content = weibullTemplate(),
    ),
    PlotTemplate(
        name = "指数分布",
        description = "寿命分析 PDF（λ=1）",
        category = PlotTemplateCategory.Statistics,
        content = exponentialTemplate(),
    ),
    PlotTemplate(
        name = "Poisson 分布",
        description = "PMF 离散事件计数",
        category = PlotTemplateCategory.Statistics,
        content = poissonTemplate(),
    ),
    PlotTemplate(
        name = "对数正态分布",
        description = "金融/生物学 PDF（μ=0, σ=0.5）",
        category = PlotTemplateCategory.Statistics,
        content = logNormalTemplate(),
    ),
    PlotTemplate(
        name = "Beta 分布",
        description = "贝叶斯先验 PDF（α=2, β=5）",
        category = PlotTemplateCategory.Statistics,
        content = betaTemplate(),
    ),
    // ---- M7+ 扩充：金融类 ----
    PlotTemplate(
        name = "移动平均",
        description = "价格 + MA5/MA20 双均线",
        category = PlotTemplateCategory.Finance,
        content = movingAverageTemplate(),
    ),
    PlotTemplate(
        name = "布林带",
        description = "价格 + MA ± 2σ 通道",
        category = PlotTemplateCategory.Finance,
        content = bollingerTemplate(),
    ),
    PlotTemplate(
        name = "收益率曲线",
        description = "国债期限结构（1M~30Y）",
        category = PlotTemplateCategory.Finance,
        content = yieldCurveTemplate(),
    ),
)

// ---------------------------------------------------------------------------
// 模板生成器
// ---------------------------------------------------------------------------

private fun lineTemplate(): PlotContent {
    val xs = (1..20).map { it.toDouble() }.toDoubleArray()
    val ys = DoubleArray(xs.size) { i -> xs[i] * 1.2 + 0.5 }
    return PlotContent(
        title = "折线图",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("y = 1.2x + 0.5", "x", "y", color = 0xFF1A73E8, lineWidth = 2f)),
    )
}

private fun scatterTemplate(): PlotContent {
    val xs = DoubleArray(30) { i -> i * 0.3 }
    val ys = DoubleArray(xs.size) { i -> sin(xs[i]) + (i % 3 - 1) * 0.15 }
    return PlotContent(
        title = "散点图",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("观测点", "x", "y",
                type = PlotSeriesType.Scatter,
                color = 0xFFEA4335,
                showMarker = true,
                markerSize = 6f,
                lineType = PlotLineType.NoLine,
            )
        ),
    )
}

private fun lineSymbolTemplate(): PlotContent {
    val xs = (1..12).map { it.toDouble() }.toDoubleArray()
    val ys = DoubleArray(xs.size) { i -> 5 + 3 * sin(xs[i] * 0.6) }
    return PlotContent(
        title = "线+标记",
        xAxis = PlotAxis("月份"),
        yAxis = PlotAxis("值"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("周期", "x", "y",
                type = PlotSeriesType.LineSymbol,
                color = 0xFF34A853,
                lineWidth = 2f,
                showMarker = true,
                marker = PlotMarker.Circle,
                markerSize = 6f,
                fillMarker = true,
            )
        ),
    )
}

private fun stepTemplate(): PlotContent {
    val xs = (0..9).map { it.toDouble() }.toDoubleArray()
    val ys = DoubleArray(xs.size) { i -> floor(xs[i] / 2) }
    return PlotContent(
        title = "阶梯图",
        xAxis = PlotAxis("t"),
        yAxis = PlotAxis("等级"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("level", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("阶跃", "t", "level",
                type = PlotSeriesType.LineHorizontalStep,
                color = 0xFFFBBC04,
                lineWidth = 2.5f,
                lineType = PlotLineType.StartHorizontal,
            )
        ),
    )
}

private fun sineTemplate(): PlotContent {
    val n = 100
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val ys = DoubleArray(n) { i -> sin(xs[i]) }
    return PlotContent(
        title = "正弦波",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("sin(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("sin(x)", "x", "y", color = 0xFF1A73E8, lineWidth = 2f)),
    )
}

private fun parabolaTemplate(): PlotContent {
    val n = 60
    val xs = DoubleArray(n) { i -> -3.0 + 6.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i -> xs[i] * xs[i] }
    return PlotContent(
        title = "抛物线 y = x²",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("x²"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("y = x²", "x", "y", color = 0xFFEA4335, lineWidth = 2.5f)),
    )
}

private fun gaussianTemplate(): PlotContent {
    val n = 80
    val xs = DoubleArray(n) { i -> -4.0 + 8.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i -> exp(-xs[i] * xs[i] / 2) / sqrt(2 * PI) }
    return PlotContent(
        title = "高斯曲线",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("φ(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("N(0,1)", "x", "y", color = 0xFF9C27B0, lineWidth = 2.5f)),
    )
}

private fun dampedOscTemplate(): PlotContent {
    val n = 120
    val xs = DoubleArray(n) { i -> i * 8.0 / (n - 1) }
    val ys = DoubleArray(n) { i -> exp(-xs[i] / 3) * sin(2 * xs[i]) }
    return PlotContent(
        title = "衰减振荡",
        xAxis = PlotAxis("t"),
        yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("e^(-t/3)·sin(2t)", "t", "y", color = 0xFF009688, lineWidth = 2f)),
    )
}

private fun sigmoidTemplate(): PlotContent {
    val n = 80
    val xs = DoubleArray(n) { i -> -6.0 + 12.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i -> 1.0 / (1 + exp(-xs[i])) }
    return PlotContent(
        title = "Sigmoid",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("σ(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("1/(1+e^(-x))", "x", "y", color = 0xFFFF5722, lineWidth = 2.5f)),
    )
}

private fun normalHistTemplate(): PlotContent {
    // 用 Box-Muller 生成正态样本（确定性种子，确保模板预览稳定）
    val rng = java.util.Random(42L)
    val n = 500
    val samples = DoubleArray(n) {
        val u1 = rng.nextDouble().coerceAtLeast(1e-10)
        val u2 = rng.nextDouble()
        sqrt(-2 * ln(u1)) * cos(2 * PI * u2)
    }
    val binCount = 20
    val min = samples.min()
    val max = samples.max()
    val width = (max - min) / binCount
    val counts = IntArray(binCount)
    for (v in samples) {
        val idx = ((v - min) / width).toInt().coerceIn(0, binCount - 1)
        counts[idx]++
    }
    val binCenters = DoubleArray(binCount) { i -> min + (i + 0.5) * width }
    return PlotContent(
        title = "正态分布直方图",
        xAxis = PlotAxis("值"),
        yAxis = PlotAxis("频数"),
        columns = listOf(
            PlotColumn("bin", PlotColumnType.Numeric, binCenters),
            PlotColumn("count", PlotColumnType.Numeric, counts.map { it.toDouble() }.toDoubleArray()),
        ),
        series = listOf(
            PlotSeries("频数", "bin", "count",
                type = PlotSeriesType.Histogram,
                color = 0xFF3F51B5,
                histBinCount = binCount,
            )
        ),
    )
}

private fun logScaleTemplate(): PlotContent {
    val xs = (1..20).map { it.toDouble() }.toDoubleArray()
    val ys = DoubleArray(xs.size) { i -> 10.0.pow(xs[i] / 4) }
    return PlotContent(
        title = "对数 Y 轴",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y", scale = PlotAxisScale.Log10),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("10^(x/4)", "x", "y", color = 0xFF607D8B, lineWidth = 2.5f)),
    )
}

private fun tanhTemplate(): PlotContent {
    val n = 80
    val xs = DoubleArray(n) { i -> -4.0 + 8.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i -> tanh(xs[i]) }
    return PlotContent(
        title = "tanh(x)",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("tanh(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("tanh", "x", "y", color = 0xFFE91E63, lineWidth = 2.5f)),
    )
}

private fun lissajousTemplate(): PlotContent {
    val n = 200
    val xs = DoubleArray(n) { i -> sin(3 * i * 2 * PI / (n - 1)) }
    val ys = DoubleArray(n) { i -> sin(2 * i * 2 * PI / (n - 1) + PI / 4) }
    return PlotContent(
        title = "Lissajous 3:2",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("3:2", "x", "y",
                type = PlotSeriesType.Line,
                color = 0xFF8BC34A,
                lineWidth = 1.8f,
                lineType = PlotLineType.Line,
            )
        ),
    )
}

// ---------------------------------------------------------------------------
// M3 分析叠加模板
// ---------------------------------------------------------------------------

/** 多项式拟合示例：y = 0.5x² - 1.5x + 2 + 噪声，叠加 2 次多项式回归 */
private fun polyFitTemplate(): PlotContent {
    val n = 40
    val rnd = java.util.Random(42)
    val xs = DoubleArray(n) { i -> -4.0 + 8.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val clean = 0.5 * xs[i] * xs[i] - 1.5 * xs[i] + 2.0
        clean + rnd.nextGaussian() * 0.8  // 加噪
    }
    return PlotContent(
        title = "多项式拟合 (2 次)",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("观测数据", "x", "y",
                type = PlotSeriesType.Scatter,
                color = 0xFF1A73E8,
                showMarker = true,
                marker = PlotMarker.Circle,
                markerSize = 5f,
                lineType = PlotLineType.NoLine,
            )
        ),
        analyses = listOf(
            PlotAnalysis.PolynomialFit(
                id = "tpl_poly",
                targetSeriesName = "观测数据",
                degree = 2,
            )
        ),
    )
}

/** 高斯峰拟合示例：带噪声高斯 + LM 拟合 */
private fun gaussianFitTemplate(): PlotContent {
    val n = 60
    val rnd = java.util.Random(7)
    val xs = DoubleArray(n) { i -> -4.0 + 8.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val area = 2.0; val mu = 0.5; val sigma = 1.2
        val clean = area / (sqrt(2 * PI) * sigma) * exp(-((xs[i] - mu) / sigma).pow(2) / 2)
        clean + rnd.nextGaussian() * 0.03
    }
    return PlotContent(
        title = "高斯峰拟合 (LM)",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("强度"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("采样", "x", "y",
                type = PlotSeriesType.Scatter,
                color = 0xFFE91E63,
                showMarker = true,
                marker = PlotMarker.Circle,
                markerSize = 4f,
                lineType = PlotLineType.NoLine,
            )
        ),
        analyses = listOf(
            PlotAnalysis.NonlinearFit(
                id = "tpl_gauss",
                targetSeriesName = "采样",
                category = FitModelCategory.Peak,
                modelTag = "gaussian",
                maxIterations = 500,
                eps = 1e-6,
            )
        ),
    )
}

/** 数据平滑示例：sin(x) + 噪声，叠加移动平均 */
private fun smoothingTemplate(): PlotContent {
    val n = 80
    val rnd = java.util.Random(123)
    val xs = DoubleArray(n) { i -> i * 2.0 * PI / (n - 1) }
    val ys = DoubleArray(n) { i -> sin(xs[i]) + rnd.nextGaussian() * 0.2 }
    return PlotContent(
        title = "移动平均平滑",
        xAxis = PlotAxis("x"),
        yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(
            PlotSeries("原始", "x", "y",
                type = PlotSeriesType.Line,
                color = 0xFF9E9E9E,
                lineWidth = 1.2f,
                lineType = PlotLineType.Line,
            )
        ),
        analyses = listOf(
            PlotAnalysis.Smoothing(
                id = "tpl_smooth",
                targetSeriesName = "原始",
                method = "moving_average",
                windowSize = 9,
                weightType = "triangular",
                padMode = "nearest",
            )
        ),
    )
}

// ===========================================================================
// M7 扩充模板（18 个）
// 对应 Origin/QtiPlot/SciDAVis/Gnuplot/Matplotlib 常见图表类型
// ===========================================================================

/** 极坐标心形线 r = 1 + cos(θ) */
private fun polarCardioidTemplate(): PlotContent {
    val n = 200
    val theta = DoubleArray(n) { i -> i * 2.0 * PI / (n - 1) }
    val r = DoubleArray(n) { i -> 1.0 + cos(theta[i]) }
    val xs = DoubleArray(n) { i -> r[i] * cos(theta[i]) }
    val ys = DoubleArray(n) { i -> r[i] * sin(theta[i]) }
    return PlotContent(
        title = "心形线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("r = 1+cos(θ)", "x", "y",
            type = PlotSeriesType.Line,
            color = 0xFFE91E63,
            lineWidth = 2.5f,
            lineType = PlotLineType.SplineCubicNatural,
        )),
    )
}

/** 三叶玫瑰 r = sin(3θ) */
private fun polarRoseTemplate(): PlotContent {
    val n = 300
    val theta = DoubleArray(n) { i -> i * 2.0 * PI / (n - 1) }
    val r = DoubleArray(n) { i -> sin(3 * theta[i]) }
    val xs = DoubleArray(n) { i -> r[i] * cos(theta[i]) }
    val ys = DoubleArray(n) { i -> r[i] * sin(theta[i]) }
    return PlotContent(
        title = "三叶玫瑰",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("r = sin(3θ)", "x", "y",
            type = PlotSeriesType.Line,
            color = 0xFF9C27B0,
            lineWidth = 2.5f,
        )),
    )
}

/** 矢量场图：(-y, x)/r 旋转场 */
private fun vectorFieldTemplate(): PlotContent {
    val pts = mutableListOf<Double>()
    val xList = mutableListOf<Double>()
    val yList = mutableListOf<Double>()
    for (i in -4..4) for (j in -4..4) {
        val x = i.toDouble(); val y = j.toDouble()
        val r = sqrt(x * x + y * y)
        if (r < 0.1) continue
        xList.add(x); yList.add(y)
        // 用起点和向量幅度编码（简化为散点+幅度值列）
        pts.add(-y / r); pts.add(x / r)
    }
    val xs = xList.toDoubleArray()
    val ys = yList.toDoubleArray()
    return PlotContent(
        title = "矢量场 (-y,x)/r",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("向量", "x", "y",
            type = PlotSeriesType.Scatter,
            color = 0xFF00BCD4,
            showMarker = true,
            marker = PlotMarker.Plus, // M7 占位：渲染层会用十字标记向量起点
            markerSize = 6f,
            lineType = PlotLineType.NoLine,
        )),
    )
}

/** 瀑布图：多光谱按 y 偏移叠加 */
private fun waterfallTemplate(): PlotContent {
    val cols = mutableListOf<PlotColumn>()
    val seriesList = mutableListOf<PlotSeries>()
    val n = 60
    val xs = DoubleArray(n) { i -> i * 0.2 }
    cols.add(PlotColumn("x", PlotColumnType.Numeric, xs))
    val colors = listOf(0xFFE91E63, 0xFFFF9800, 0xFF4CAF50, 0xFF2196F3, 0xFF9C27B0)
    for (k in 0..4) {
        val ys = DoubleArray(n) { i ->
            val x = xs[i]
            // 高斯峰 + 偏移
            exp(-((x - 3 - k * 1.5).pow(2)) / 2.0) + k * 0.3
        }
        val colName = "光谱$k"
        cols.add(PlotColumn(colName, PlotColumnType.Numeric, ys))
        seriesList.add(PlotSeries("样品$k", "x", colName,
            type = PlotSeriesType.Line,
            color = colors[k],
            lineWidth = 1.8f,
        ))
    }
    return PlotContent(
        title = "光谱瀑布图",
        xAxis = PlotAxis("波长"), yAxis = PlotAxis("强度"),
        columns = cols,
        series = seriesList,
    )
}

/** Smith 圆图：等电阻圆 + 等电抗圆 */
private fun smithChartTemplate(): PlotContent {
    val seriesList = mutableListOf<PlotSeries>()
    val cols = mutableListOf<PlotColumn>()
    // 等电阻圆 r = 0, 0.2, 0.5, 1, 2, 5
    val rValues = listOf(0.0, 0.2, 0.5, 1.0, 2.0, 5.0)
    rValues.forEachIndexed { idx, r ->
        val n = 100
        val xs = DoubleArray(n) { i -> -1.0 + 2.0 * i / (n - 1) }
        val ys = DoubleArray(n) { i ->
            val x = xs[i]
            val cr = 1.0 / (1 + r)
            val cx = cr - 1
            val dy = cr * cr - (x - cx) * (x - cx)
            if (dy < 0) 0.0 else sqrt(dy)
        }
        val colX = "sr${idx}_x"; val colY = "sr${idx}_y"
        cols.add(PlotColumn(colX, PlotColumnType.Numeric, xs))
        cols.add(PlotColumn(colY, PlotColumnType.Numeric, ys))
        seriesList.add(PlotSeries("r=$r", colX, colY,
            type = PlotSeriesType.Line,
            color = 0xFF4CAF50,
            lineWidth = 1f,
        ))
    }
    return PlotContent(
        title = "Smith 圆图",
        xAxis = PlotAxis("Re"), yAxis = PlotAxis("Im"),
        columns = cols,
        series = seriesList,
    )
}

/** 三元图：三组分相图 */
private fun ternaryTemplate(): PlotContent {
    val n = 50
    val xs = DoubleArray(n) { i -> i * 0.02 }
    val ys = DoubleArray(n) { i -> 0.5 + 0.3 * sin(xs[i] * 3 * PI) }
    return PlotContent(
        title = "三元相图",
        xAxis = PlotAxis("组分 A"), yAxis = PlotAxis("组分 B"),
        columns = listOf(
            PlotColumn("A", PlotColumnType.Numeric, xs),
            PlotColumn("B", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("合金路径", "A", "B",
            type = PlotSeriesType.LineSymbol,
            color = 0xFF795548,
            lineWidth = 2f,
            showMarker = true,
            marker = PlotMarker.Diamond,
            markerSize = 5f,
        )),
    )
}

/** 烛台图：K 线 OHLC */
private fun candlestickTemplate(): PlotContent {
    val rnd = java.util.Random(42)
    val n = 30
    val opens = DoubleArray(n)
    val closes = DoubleArray(n)
    val highs = DoubleArray(n)
    val lows = DoubleArray(n)
    var price = 100.0
    for (i in 0 until n) {
        opens[i] = price
        val change = rnd.nextGaussian() * 2
        closes[i] = (price + change).coerceAtLeast(80.0)
        highs[i] = max(opens[i], closes[i]) + abs(rnd.nextGaussian()) * 1.5
        lows[i] = min(opens[i], closes[i]) - abs(rnd.nextGaussian()) * 1.5
        price = closes[i]
    }
    val days = DoubleArray(n) { i -> (i + 1).toDouble() }
    return PlotContent(
        title = "K 线图",
        xAxis = PlotAxis("日"), yAxis = PlotAxis("价格"),
        columns = listOf(
            PlotColumn("day", PlotColumnType.Numeric, days),
            PlotColumn("open", PlotColumnType.Numeric, opens),
            PlotColumn("close", PlotColumnType.Numeric, closes),
            PlotColumn("high", PlotColumnType.Numeric, highs),
            PlotColumn("low", PlotColumnType.Numeric, lows),
        ),
        series = listOf(PlotSeries("收盘", "day", "close",
            type = PlotSeriesType.LineSymbol,
            color = 0xFFFF5722,
            lineWidth = 1.5f,
            showMarker = true,
            marker = PlotMarker.Square,
            markerSize = 7f,
            fillMarker = true,
        )),
    )
}

/** 双纵轴图：温度 + 湿度 */
private fun dualYAxisTemplate(): PlotContent {
    val n = 24
    val hours = DoubleArray(n) { i -> i.toDouble() }
    val temps = DoubleArray(n) { i -> 15 + 10 * sin((i - 6) * PI / 12) }
    val humids = DoubleArray(n) { i -> 70 - 30 * sin((i - 6) * PI / 12) }
    return PlotContent(
        title = "双纵轴：温度/湿度",
        xAxis = PlotAxis("小时"),
        yAxis = PlotAxis("温度 (°C)"),
        columns = listOf(
            PlotColumn("h", PlotColumnType.Numeric, hours),
            PlotColumn("T", PlotColumnType.Numeric, temps),
            PlotColumn("H", PlotColumnType.Numeric, humids),
        ),
        series = listOf(
            PlotSeries("温度", "h", "T",
                type = PlotSeriesType.Line,
                color = 0xFFF44336,
                lineWidth = 2.5f,
            ),
            PlotSeries("湿度", "h", "H",
                type = PlotSeriesType.Line,
                color = 0xFF2196F3,
                lineWidth = 2.5f,
                dashPattern = listOf(8f, 4f),
            ),
        ),
    )
}

/** 帕累托图：缺陷原因 80/20 */
private fun paretoTemplate(): PlotContent {
    val cats = listOf("尺寸", "划痕", "色差", "变形", "缺件", "其他")
    val counts = doubleArrayOf(45.0, 30.0, 15.0, 8.0, 5.0, 2.0)
    val total = counts.sum()
    val cumulative = DoubleArray(counts.size) { i ->
        counts.take(i + 1).sum() / total * 100
    }
    val xIdx = DoubleArray(cats.size) { i -> (i + 1).toDouble() }
    return PlotContent(
        title = "帕累托图",
        xAxis = PlotAxis("类别"), yAxis = PlotAxis("频数 / 累计 %"),
        columns = listOf(
            PlotColumn("idx", PlotColumnType.Numeric, xIdx),
            PlotColumn("count", PlotColumnType.Numeric, counts),
            PlotColumn("cum", PlotColumnType.Numeric, cumulative),
        ),
        series = listOf(
            PlotSeries("缺陷数", "idx", "count",
                type = PlotSeriesType.BarPlot,
                color = 0xFF607D8B,
            ),
            PlotSeries("累计 %", "idx", "cum",
                type = PlotSeriesType.LineSymbol,
                color = 0xFFFF5722,
                lineWidth = 2f,
                showMarker = true,
                marker = PlotMarker.Circle,
                markerSize = 6f,
            ),
        ),
    )
}

/** 洛伦兹曲线：收入不平等 */
private fun lorenzTemplate(): PlotContent {
    val n = 50
    val population = DoubleArray(n + 1) { i -> i.toDouble() / n }
    // 不平等分布：洛伦兹曲线下凹
    val income = DoubleArray(n + 1) { i ->
        val p = i.toDouble() / n
        // 简化：y = p^2.2
        p.pow(2.2)
    }
    return PlotContent(
        title = "洛伦兹曲线",
        xAxis = PlotAxis("人口累计 %"), yAxis = PlotAxis("收入累计 %"),
        columns = listOf(
            PlotColumn("p", PlotColumnType.Numeric, population),
            PlotColumn("L", PlotColumnType.Numeric, income),
        ),
        series = listOf(
            PlotSeries("完全平等", "p", "p",
                type = PlotSeriesType.Line,
                color = 0xFF9E9E9E,
                lineWidth = 1.5f,
                dashPattern = listOf(6f, 4f),
            ),
            PlotSeries("实际分布", "p", "L",
                type = PlotSeriesType.Line,
                color = 0xFFE91E63,
                lineWidth = 2.5f,
            ),
        ),
    )
}

/** 误差棒图：测量值 ± σ */
private fun errorBarTemplate(): PlotContent {
    val rnd = java.util.Random(7)
    val n = 12
    val xs = DoubleArray(n) { i -> (i + 1).toDouble() }
    val ys = DoubleArray(n) { i -> 5 + 2 * sin(xs[i] * 0.6) + rnd.nextGaussian() * 0.3 }
    val errors = DoubleArray(n) { i -> 0.3 + abs(rnd.nextGaussian()) * 0.4 }
    return PlotContent(
        title = "测量值 ± 误差",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
            PlotColumn("err", PlotColumnType.Numeric, errors),
        ),
        series = listOf(PlotSeries("测量", "x", "y",
            type = PlotSeriesType.ScatterYError,
            color = 0xFF3F51B5,
            showMarker = true,
            marker = PlotMarker.Circle,
            markerSize = 7f,
            fillMarker = true,
            errorColumnName = "err",
        )),
    )
}

/** 箱线图：三组样本分布对比 */
private fun boxPlotTemplate(): PlotContent {
    val rnd = java.util.Random(11)
    val n = 40
    val g1 = DoubleArray(n) { rnd.nextGaussian() * 1.0 + 5 }
    val g2 = DoubleArray(n) { rnd.nextGaussian() * 1.5 + 6 }
    val g3 = DoubleArray(n) { rnd.nextGaussian() * 0.8 + 7 }
    val idx = DoubleArray(n * 3) { i -> (i / n + 1).toDouble() }
    val all = DoubleArray(n * 3) { i ->
        when (i / n) { 0 -> g1[i % n]; 1 -> g2[i % n]; else -> g3[i % n] }
    }
    return PlotContent(
        title = "三组样本箱线图",
        xAxis = PlotAxis("组"), yAxis = PlotAxis("值"),
        columns = listOf(
            PlotColumn("g", PlotColumnType.Numeric, idx),
            PlotColumn("v", PlotColumnType.Numeric, all),
        ),
        series = listOf(PlotSeries("样本", "g", "v",
            type = PlotSeriesType.BoxPlot,
            color = 0xFF009688,
        )),
    )
}

/** KDE 核密度：双峰分布 — KDE 系列类型自带密度曲线与填充 */
private fun kdeTemplate(): PlotContent {
    val rnd = java.util.Random(5)
    val rawData = DoubleArray(200) { i ->
        if (i % 2 == 0) rnd.nextGaussian() * 0.8 - 2
        else rnd.nextGaussian() * 0.8 + 2
    }
    return PlotContent(
        title = "KDE 双峰分布",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("密度"),
        columns = listOf(
            PlotColumn("val", PlotColumnType.Numeric, rawData),
        ),
        series = listOf(PlotSeries("密度", "val", "val",
            type = PlotSeriesType.KDE,
            color = 0xFF7B1FA2,
            lineWidth = 2.5f,
        )),
    )
}

/** QQ 正态图 — QQPlot 系列类型自动算分位数并画过四分位的参考线 */
private fun qqNormalTemplate(): PlotContent {
    val rnd = java.util.Random(9)
    val data = DoubleArray(60) { rnd.nextGaussian() }
    return PlotContent(
        title = "QQ 正态图",
        xAxis = PlotAxis("理论分位数"), yAxis = PlotAxis("样本分位数"),
        columns = listOf(
            PlotColumn("样本值", PlotColumnType.Numeric, data),
        ),
        series = listOf(PlotSeries("样本", "样本值", "样本值",
            type = PlotSeriesType.QQPlot,
            color = 0xFF673AB7,
            marker = PlotMarker.Circle,
            markerSize = 6f,
            fillMarker = true,
        )),
    )
}

/** ROC 曲线 */
private fun rocCurveTemplate(): PlotContent {
    val n = 50
    val fpr = DoubleArray(n + 1) { i -> i.toDouble() / n }
    // 良好分类器：上凸曲线，AUC ≈ 0.85
    val tpr = DoubleArray(n + 1) { i -> 1 - (1 - i.toDouble() / n).pow(2.5) }
    return PlotContent(
        title = "ROC 曲线 (AUC≈0.85)",
        xAxis = PlotAxis("FPR"), yAxis = PlotAxis("TPR"),
        columns = listOf(
            PlotColumn("f", PlotColumnType.Numeric, fpr),
            PlotColumn("t", PlotColumnType.Numeric, tpr),
        ),
        series = listOf(
            PlotSeries("随机", "f", "f",
                type = PlotSeriesType.Line,
                color = 0xFF9E9E9E,
                lineWidth = 1.5f,
                dashPattern = listOf(6f, 4f),
            ),
            PlotSeries("分类器", "f", "t",
                type = PlotSeriesType.Line,
                color = 0xFF4CAF50,
                lineWidth = 2.5f,
            ),
        ),
    )
}

/** Kaplan-Meier 生存曲线 */
private fun kaplanMeierTemplate(): PlotContent {
    // 简化：阶梯下降的生存函数 + 删失点
    val times = doubleArrayOf(0.0, 2.0, 2.0, 5.0, 5.0, 5.0, 8.0, 10.0, 12.0, 12.0, 15.0, 18.0, 20.0, 22.0, 25.0)
    val survived = doubleArrayOf(1.0, 0.93, 0.93, 0.85, 0.85, 0.85, 0.75, 0.65, 0.55, 0.55, 0.40, 0.30, 0.20, 0.10, 0.0)
    return PlotContent(
        title = "Kaplan-Meier 生存曲线",
        xAxis = PlotAxis("时间 (月)"), yAxis = PlotAxis("生存率"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, times),
            PlotColumn("S", PlotColumnType.Numeric, survived),
        ),
        series = listOf(PlotSeries("生存函数", "t", "S",
            type = PlotSeriesType.LineHorizontalStep,
            color = 0xFF00BCD4,
            lineWidth = 2.5f,
            showMarker = true,
            marker = PlotMarker.Plus,  // + 表示删失
            markerSize = 6f,
        )),
    )
}

/** 气泡图：三维关系 */
private fun bubbleTemplate(): PlotContent {
    val rnd = java.util.Random(15)
    val n = 20
    val xs = DoubleArray(n) { rnd.nextDouble() * 10 }
    val ys = DoubleArray(n) { rnd.nextDouble() * 10 }
    val sizes = DoubleArray(n) { 50 + rnd.nextDouble() * 200 }
    return PlotContent(
        title = "气泡图（GDP-人口-面积）",
        xAxis = PlotAxis("GDP"), yAxis = PlotAxis("人口"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
            PlotColumn("s", PlotColumnType.Numeric, sizes),
        ),
        series = listOf(PlotSeries("国家", "x", "y",
            type = PlotSeriesType.Scatter,
            color = 0xFFFF9800,
            showMarker = true,
            marker = PlotMarker.Circle,
            markerSize = 14f,
            fillMarker = true,
            lineType = PlotLineType.NoLine,
            errorColumnName = "s",  // 借用误差棒列编码气泡大小
        )),
    )
}

/** 雷达图：6 维性能对比 */
private fun radarTemplate(): PlotContent {
    val dims = listOf("速度", "功耗", "成本", "可靠性", "可维护性", "扩展性")
    val productA = doubleArrayOf(0.8, 0.6, 0.7, 0.9, 0.8, 0.7)
    val productB = doubleArrayOf(0.6, 0.9, 0.5, 0.7, 0.6, 0.9)
    val n = dims.size
    // 闭合：第一个点重复在末尾
    val xs = DoubleArray(n + 1) { i -> cos(2 * PI * i / n) }
    val ysA = DoubleArray(n + 1) { i -> productA[i % n] * sin(2 * PI * i / n) }
    val ysB = DoubleArray(n + 1) { i -> productB[i % n] * sin(2 * PI * i / n) }
    val xsScaledA = DoubleArray(n + 1) { i -> xs[i] * productA[i % n] }
    val xsScaledB = DoubleArray(n + 1) { i -> xs[i] * productB[i % n] }
    return PlotContent(
        title = "雷达图：产品对比",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("xA", PlotColumnType.Numeric, xsScaledA),
            PlotColumn("yA", PlotColumnType.Numeric, ysA),
            PlotColumn("xB", PlotColumnType.Numeric, xsScaledB),
            PlotColumn("yB", PlotColumnType.Numeric, ysB),
        ),
        series = listOf(
            PlotSeries("产品 A", "xA", "yA",
                type = PlotSeriesType.Line,
                color = 0xFFE91E63,
                lineWidth = 2f,
                showMarker = true,
                marker = PlotMarker.Circle,
                markerSize = 5f,
            ),
            PlotSeries("产品 B", "xB", "yB",
                type = PlotSeriesType.Line,
                color = 0xFF3F51B5,
                lineWidth = 2f,
                showMarker = true,
                marker = PlotMarker.Square,
                markerSize = 5f,
            ),
        ),
    )
}

/** 平行坐标系：5 维多变量 */
private fun parallelCoordsTemplate(): PlotContent {
    val rnd = java.util.Random(21)
    val n = 8  // 样本数
    val dims = 5
    val cols = mutableListOf<PlotColumn>()
    val seriesList = mutableListOf<PlotSeries>()
    // 每条样本是一条折线，跨越 5 个维度
    // 这里简化：用样本 0 的折线作为示例
    val colors = listOf(0xFFE91E63, 0xFF3F51B5, 0xFF4CAF50, 0xFFFF9800, 0xFF9C27B0,
        0xFF00BCD4, 0xFF795548, 0xFF607D8B)
    val xs = DoubleArray(dims) { i -> (i + 1).toDouble() }
    for (s in 0 until n) {
        val ys = DoubleArray(dims) { i -> rnd.nextDouble() * 10 }
        val colName = "s${s}_y"
        cols.add(PlotColumn(colName, PlotColumnType.Numeric, ys))
        seriesList.add(PlotSeries("样本$s", "x", colName,
            type = PlotSeriesType.Line,
            color = colors[s % colors.size],
            lineWidth = 1.5f,
            dashPattern = listOf(2f, 2f),
        ))
    }
    cols.add(PlotColumn("x", PlotColumnType.Numeric, xs))
    return PlotContent(
        title = "平行坐标系",
        xAxis = PlotAxis("维度"), yAxis = PlotAxis("值"),
        columns = cols,
        series = seriesList,
    )
}

/** 堆叠面积图：三类别累积占比 */
private fun stackedAreaTemplate(): PlotContent {
    val n = 30
    val xs = DoubleArray(n) { i -> i.toDouble() }
    val y1 = DoubleArray(n) { i -> 10 + 2 * sin(i * 0.3) }
    val y2 = DoubleArray(n) { i -> 15 + 3 * cos(i * 0.2) }
    val y3 = DoubleArray(n) { i -> 8 + i * 0.3 }
    return PlotContent(
        title = "堆叠面积图",
        xAxis = PlotAxis("月份"), yAxis = PlotAxis("销量"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("A", PlotColumnType.Numeric, y1),
            PlotColumn("B", PlotColumnType.Numeric, y2),
            PlotColumn("C", PlotColumnType.Numeric, y3),
        ),
        series = listOf(
            PlotSeries("产品 A", "x", "A",
                type = PlotSeriesType.Line,
                color = 0xFFFF5722,
                lineWidth = 2f,
                fillMarker = true,  // M7 占位：渲染层会填充到底
            ),
            PlotSeries("产品 B", "x", "B",
                type = PlotSeriesType.Line,
                color = 0xFFFFC107,
                lineWidth = 2f,
                fillMarker = true,
            ),
            PlotSeries("产品 C", "x", "C",
                type = PlotSeriesType.Line,
                color = 0xFF4CAF50,
                lineWidth = 2f,
                fillMarker = true,
            ),
        ),
    )
}

/** 热力图：8×8 矩阵 */
private fun heatmapTemplate(): PlotContent {
    val n = 8
    val cells = n * n
    val xs = DoubleArray(cells) { i -> (i % n).toDouble() }
    val ys = DoubleArray(cells) { i -> (i / n).toDouble() }
    val values = DoubleArray(cells) { i ->
        val x = i % n; val y = i / n
        val cx = 3.5; val cy = 3.5
        val d = sqrt((x - cx).pow(2) + (y - cy).pow(2))
        exp(-d * d / 8)
    }
    return PlotContent(
        title = "热力图 8×8",
        xAxis = PlotAxis("列"), yAxis = PlotAxis("行"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
            PlotColumn("v", PlotColumnType.Numeric, values),
        ),
        series = listOf(PlotSeries("值", "x", "y",
            type = PlotSeriesType.Scatter,
            color = 0xFFE91E63,
            showMarker = true,
            marker = PlotMarker.Square,
            markerSize = 20f,
            fillMarker = true,
            lineType = PlotLineType.NoLine,
        )),
    )
}

/** 饼图：5 类别占比 */
private fun pieTemplate(): PlotContent {
    val labels = listOf("A", "B", "C", "D", "E")
    val values = doubleArrayOf(30.0, 25.0, 20.0, 15.0, 10.0)
    // 饼图用极坐标表示：每个扇区一条曲线
    val seriesList = mutableListOf<PlotSeries>()
    val cols = mutableListOf<PlotColumn>()
    cols.add(PlotColumn("label", PlotColumnType.Text, textValues = labels))
    cols.add(PlotColumn("v", PlotColumnType.Numeric, values))
    // 用一个数据列表示每个扇区的边界点
    val colors = listOf(0xFFE91E63, 0xFF3F51B5, 0xFF4CAF50, 0xFFFFC107, 0xFF9C27B0)
    var cumAngle = 0.0
    for (i in labels.indices) {
        val angle = values[i] / values.sum() * 2 * PI
        val n = 30
        val xs = DoubleArray(n + 1) { j -> cos(cumAngle + j * angle / n) }
        val ys = DoubleArray(n + 1) { j -> sin(cumAngle + j * angle / n) }
        val colX = "pie${i}_x"; val colY = "pie${i}_y"
        cols.add(PlotColumn(colX, PlotColumnType.Numeric, xs))
        cols.add(PlotColumn(colY, PlotColumnType.Numeric, ys))
        seriesList.add(PlotSeries(labels[i], colX, colY,
            type = PlotSeriesType.Line,
            color = colors[i],
            lineWidth = 2f,
            fillMarker = true,
        ))
        cumAngle += angle
    }
    return PlotContent(
        title = "饼图",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = cols,
        series = seriesList,
    )
}

// ===========================================================================
// M7+ 扩充模板生成器（参考 LabPlot 函数图 / Origin 模板 / matplotlib gallery）
// ===========================================================================

/** 对数螺旋：r = a·e^(b·θ)，鹦鹉螺壳形 */
private fun logSpiralTemplate(): PlotContent {
    val n = 200
    val a = 0.1
    val b = 0.18
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val r = DoubleArray(n) { i -> a * exp(b * xs[i]) }
    val px = DoubleArray(n) { i -> r[i] * cos(xs[i]) }
    val py = DoubleArray(n) { i -> r[i] * sin(xs[i]) }
    return PlotContent(
        title = "对数螺旋",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, px),
            PlotColumn("y", PlotColumnType.Numeric, py),
        ),
        series = listOf(PlotSeries("r = 0.1·e^(0.18θ)", "x", "y", color = 0xFF00897B, lineWidth = 2.5f)),
    )
}

/** 阿基米德螺线：r = a·θ */
private fun archimedeanSpiralTemplate(): PlotContent {
    val n = 300
    val a = 0.15
    val xs = DoubleArray(n) { i -> i * 8 * PI / (n - 1) }
    val r = DoubleArray(n) { i -> a * xs[i] }
    val px = DoubleArray(n) { i -> r[i] * cos(xs[i]) }
    val py = DoubleArray(n) { i -> r[i] * sin(xs[i]) }
    return PlotContent(
        title = "阿基米德螺线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, px),
            PlotColumn("y", PlotColumnType.Numeric, py),
        ),
        series = listOf(PlotSeries("r = 0.15θ", "x", "y", color = 0xFFE65100, lineWidth = 2.5f)),
    )
}

/** 摆线：x = r(t-sin t), y = r(1-cos t) */
private fun cycloidTemplate(): PlotContent {
    val n = 200
    val r = 1.0
    val ts = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val xs = DoubleArray(n) { i -> r * (ts[i] - sin(ts[i])) }
    val ys = DoubleArray(n) { i -> r * (1 - cos(ts[i])) }
    return PlotContent(
        title = "摆线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("摆线 r=1", "x", "y", color = 0xFF6A1B9A, lineWidth = 2.5f),
            PlotSeries("底线", "x", "y", color = 0xFF9E9E9E, lineWidth = 1f, dashPattern = listOf(6f, 4f))),
    )
}

/** 双曲线：x²/a² - y²/b² = 1，绘制两支 */
private fun hyperbolaTemplate(): PlotContent {
    val n = 100
    val a = 2.0
    val b = 1.5
    val ts = DoubleArray(n) { i -> -3.0 + 6.0 * i / (n - 1) }  // 参数化 t = x/a (|t|>=1)
    val xs1 = DoubleArray(n) { i -> a * cosh(ts[i]) }
    val ys1 = DoubleArray(n) { i -> b * sinh(ts[i]) }
    val xs2 = DoubleArray(n) { i -> -a * cosh(ts[i]) }
    val ys2 = DoubleArray(n) { i -> b * sinh(ts[i]) }
    // 渐近线 y = ±(b/a)x
    val ax = doubleArrayOf(-5.0, 5.0)
    val ay1 = doubleArrayOf(-b / a * 5.0, b / a * 5.0)
    val ay2 = doubleArrayOf(b / a * 5.0, -b / a * 5.0)
    return PlotContent(
        title = "双曲线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x1", PlotColumnType.Numeric, xs1),
            PlotColumn("y1", PlotColumnType.Numeric, ys1),
            PlotColumn("x2", PlotColumnType.Numeric, xs2),
            PlotColumn("y2", PlotColumnType.Numeric, ys2),
            PlotColumn("ax", PlotColumnType.Numeric, ax),
            PlotColumn("ay1", PlotColumnType.Numeric, ay1),
            PlotColumn("ay2", PlotColumnType.Numeric, ay2),
        ),
        series = listOf(
            PlotSeries("右支", "x1", "y1", color = 0xFFD32F2F, lineWidth = 2.5f),
            PlotSeries("左支", "x2", "y2", color = 0xFFD32F2F, lineWidth = 2.5f),
            PlotSeries("渐近线+", "ax", "ay1", color = 0xFF9E9E9E, lineWidth = 1f, dashPattern = listOf(5f, 4f)),
            PlotSeries("渐近线-", "ax", "ay2", color = 0xFF9E9E9E, lineWidth = 1f, dashPattern = listOf(5f, 4f)),
        ),
    )
}

/** 椭圆：x = a·cos t, y = b·sin t */
private fun ellipseTemplate(): PlotContent {
    val n = 120
    val a = 3.0
    val b = 2.0
    val ts = DoubleArray(n) { i -> i * 2 * PI / (n - 1) }
    val xs = DoubleArray(n) { i -> a * cos(ts[i]) }
    val ys = DoubleArray(n) { i -> b * sin(ts[i]) }
    return PlotContent(
        title = "椭圆 (a=3, b=2)",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("x²/9 + y²/4 = 1", "x", "y", color = 0xFF1565C0, lineWidth = 2.5f)),
    )
}

/** 星形线：x = cos³t, y = sin³t */
private fun astroidTemplate(): PlotContent {
    val n = 200
    val ts = DoubleArray(n) { i -> i * 2 * PI / (n - 1) }
    val xs = DoubleArray(n) { i -> cos(ts[i]).let { c -> c * c * c } }
    val ys = DoubleArray(n) { i -> sin(ts[i]).let { s -> s * s * s } }
    return PlotContent(
        title = "星形线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("x^(2/3) + y^(2/3) = 1", "x", "y", color = 0xFFAD1457, lineWidth = 2.5f)),
    )
}

/** 心形线（笛卡尔形式）：x⁴+y⁴ = a·(x²+y²)，参数化 */
private fun cardioidCartesianTemplate(): PlotContent {
    val n = 200
    val ts = DoubleArray(n) { i -> i * 2 * PI / (n - 1) }
    // 心形参数方程（朝上）：x = sin(t)·(1+cos(t))·0.5, y = cos(t)·(1+cos(t))·0.5
    val xs = DoubleArray(n) { i -> 2.0 * sin(ts[i]) * (1 + cos(ts[i])) }
    val ys = DoubleArray(n) { i -> 2.0 * cos(ts[i]) * (1 + cos(ts[i])) - 1.0 }
    return PlotContent(
        title = "心形线",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("心形线", "x", "y", color = 0xFFE91E63, lineWidth = 2.5f)),
    )
}

/** 方波：Fourier 级数前 7 项 4/π·Σ sin((2k-1)x)/(2k-1) */
private fun squareWaveTemplate(): PlotContent {
    val n = 400
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) - 2 * PI }
    val ys = DoubleArray(n) { i ->
        var s = 0.0
        for (k in 1..7) {
            val m = 2 * k - 1
            s += sin(m * xs[i]) / m
        }
        4.0 / PI * s
    }
    return PlotContent(
        title = "方波（Fourier 展开）",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("方波", "x", "y", color = 0xFF455A64, lineWidth = 2f)),
    )
}

/** 锯齿波：Fourier 级数前 10 项 2/π·Σ (-1)^(k+1) sin(kx)/k */
private fun sawtoothWaveTemplate(): PlotContent {
    val n = 400
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) - 2 * PI }
    val ys = DoubleArray(n) { i ->
        var s = 0.0
        for (k in 1..10) {
            s += if (k % 2 == 1) sin(k * xs[i]) / k else -sin(k * xs[i]) / k
        }
        2.0 / PI * s
    }
    return PlotContent(
        title = "锯齿波（Fourier 展开）",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("y"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("锯齿波", "x", "y", color = 0xFF5D4037, lineWidth = 2f)),
    )
}

/** AM 调制：(1 + 0.5cos(ωm·t))·cos(ωc·t)，ωc=10, ωm=1 */
private fun amModulationTemplate(): PlotContent {
    val n = 500
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val ys = DoubleArray(n) { i -> (1 + 0.5 * cos(xs[i])) * cos(10 * xs[i]) }
    val env = DoubleArray(n) { i -> 1 + 0.5 * cos(xs[i]) }
    val envN = DoubleArray(n) { i -> -(1 + 0.5 * cos(xs[i])) }
    return PlotContent(
        title = "AM 调制",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
            PlotColumn("env", PlotColumnType.Numeric, env),
            PlotColumn("envN", PlotColumnType.Numeric, envN),
        ),
        series = listOf(
            PlotSeries("AM 信号", "t", "y", color = 0xFF1976D2, lineWidth = 1.5f),
            PlotSeries("包络+", "t", "env", color = 0xFFE64A19, lineWidth = 1.2f, dashPattern = listOf(4f, 3f)),
            PlotSeries("包络-", "t", "envN", color = 0xFFE64A19, lineWidth = 1.2f, dashPattern = listOf(4f, 3f)),
        ),
    )
}

/** FM 调制：cos(ωc·t + β·sin(ωm·t))，ωc=10, ωm=1, β=4 */
private fun fmModulationTemplate(): PlotContent {
    val n = 500
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val ys = DoubleArray(n) { i -> cos(10 * xs[i] + 4 * sin(xs[i])) }
    return PlotContent(
        title = "FM 调制",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("FM 信号 β=4", "t", "y", color = 0xFF00838F, lineWidth = 1.5f)),
    )
}

/** Chirp 线性扫频：cos(2π(f0·t + 0.5·k·t²))，f0=1, k=2 */
private fun chirpTemplate(): PlotContent {
    val n = 500
    val xs = DoubleArray(n) { i -> i * 4.0 / (n - 1) }
    val ys = DoubleArray(n) { i -> cos(2 * PI * (1 * xs[i] + 0.5 * 2 * xs[i] * xs[i])) }
    return PlotContent(
        title = "Chirp 线性扫频",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("Chirp", "t", "y", color = 0xFF6A1B9A, lineWidth = 1.5f)),
    )
}

/** 谐波叠加：基波 + 2/3/4 次谐波 */
private fun harmonicsTemplate(): PlotContent {
    val n = 300
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val fund = DoubleArray(n) { i -> sin(xs[i]) }
    val h2 = DoubleArray(n) { i -> sin(2 * xs[i]) * 0.5 }
    val h3 = DoubleArray(n) { i -> sin(3 * xs[i]) * 0.33 }
    val h4 = DoubleArray(n) { i -> sin(4 * xs[i]) * 0.25 }
    val sum = DoubleArray(n) { i -> fund[i] + h2[i] + h3[i] + h4[i] }
    return PlotContent(
        title = "谐波叠加",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("fund", PlotColumnType.Numeric, fund),
            PlotColumn("h2", PlotColumnType.Numeric, h2),
            PlotColumn("h3", PlotColumnType.Numeric, h3),
            PlotColumn("h4", PlotColumnType.Numeric, h4),
            PlotColumn("sum", PlotColumnType.Numeric, sum),
        ),
        series = listOf(
            PlotSeries("基波", "t", "fund", color = 0xFF90A4AE, lineWidth = 1.2f, dashPattern = listOf(3f, 2f)),
            PlotSeries("合成", "t", "sum", color = 0xFFD32F2F, lineWidth = 2.5f),
        ),
    )
}

/** 高斯白噪声：N=200 时域采样（确定性种子） */
private fun whiteNoiseTemplate(): PlotContent {
    val rng = java.util.Random(2024L)
    val n = 200
    val xs = DoubleArray(n) { i -> i * 0.05 }
    val ys = DoubleArray(n) {
        val u1 = rng.nextDouble().coerceAtLeast(1e-10)
        val u2 = rng.nextDouble()
        sqrt(-2 * ln(u1)) * cos(2 * PI * u2)
    }
    return PlotContent(
        title = "高斯白噪声",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("幅度"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("白噪声 σ=1", "t", "y",
            type = PlotSeriesType.Line,
            color = 0xFF455A64, lineWidth = 1f,
            showMarker = true, marker = PlotMarker.Circle, markerSize = 3.5f, fillMarker = true)),
    )
}

/** 阻尼振动：A·e^(-γt)·cos(ωt) + 包络 */
private fun dampedVibrationTemplate(): PlotContent {
    val n = 300
    val gamma = 0.3
    val omega = 4.0
    val xs = DoubleArray(n) { i -> i * 8.0 / (n - 1) }
    val ys = DoubleArray(n) { i -> exp(-gamma * xs[i]) * cos(omega * xs[i]) }
    val env = DoubleArray(n) { i -> exp(-gamma * xs[i]) }
    val envN = DoubleArray(n) { i -> -exp(-gamma * xs[i]) }
    return PlotContent(
        title = "阻尼振动",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("x(t)"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
            PlotColumn("env", PlotColumnType.Numeric, env),
            PlotColumn("envN", PlotColumnType.Numeric, envN),
        ),
        series = listOf(
            PlotSeries("x(t)", "t", "y", color = 0xFF1565C0, lineWidth = 1.8f),
            PlotSeries("包络", "t", "env", color = 0xFFD32F2F, lineWidth = 1.2f, dashPattern = listOf(5f, 3f)),
            PlotSeries("-包络", "t", "envN", color = 0xFFD32F2F, lineWidth = 1.2f, dashPattern = listOf(5f, 3f)),
        ),
    )
}

/** 共振曲线：幅频响应 A(ω) = 1/√((ω0²-ω²)²+(2γω)²)，ω0=1, γ=0.1 */
private fun resonanceTemplate(): PlotContent {
    val n = 300
    val w0 = 1.0
    val gamma = 0.1
    val xs = DoubleArray(n) { i -> 0.01 + 2.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val denom = (w0 * w0 - xs[i] * xs[i]).let { it * it } + (2 * gamma * xs[i]).let { it * it }
        1.0 / sqrt(denom)
    }
    return PlotContent(
        title = "共振曲线",
        xAxis = PlotAxis("ω"), yAxis = PlotAxis("A(ω)"),
        columns = listOf(
            PlotColumn("w", PlotColumnType.Numeric, xs),
            PlotColumn("A", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("幅频响应", "w", "A", color = 0xFFC2185B, lineWidth = 2.5f)),
    )
}

/** 抛体运动：v0=10 m/s, θ=45°, g=9.8 */
private fun projectileTemplate(): PlotContent {
    val v0 = 10.0
    val theta = PI / 4
    val g = 9.8
    val vx = v0 * cos(theta)
    val vy = v0 * sin(theta)
    val tEnd = 2 * vy / g
    val n = 60
    val xs = DoubleArray(n) { i -> vx * tEnd * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val t = tEnd * i / (n - 1)
        vy * t - 0.5 * g * t * t
    }
    return PlotContent(
        title = "抛体运动 (45°)",
        xAxis = PlotAxis("x (m)"), yAxis = PlotAxis("y (m)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("轨迹", "x", "y",
            color = 0xFF2E7D32, lineWidth = 2.5f,
            showMarker = true, marker = PlotMarker.Circle, markerSize = 4f, fillMarker = true)),
    )
}

/** Lennard-Jones 势能：U(r) = 4ε[(σ/r)¹² - (σ/r)⁶]，ε=1, σ=1 */
private fun lennardJonesTemplate(): PlotContent {
    val n = 300
    val xs = DoubleArray(n) { i -> 0.9 + 4.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val sr6 = 1.0 / xs[i].let { it * it * it * it * it * it }
        4.0 * (sr6 * sr6 - sr6)
    }
    return PlotContent(
        title = "Lennard-Jones 势能",
        xAxis = PlotAxis("r/σ"), yAxis = PlotAxis("U/ε"),
        columns = listOf(
            PlotColumn("r", PlotColumnType.Numeric, xs),
            PlotColumn("U", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("LJ 势能", "r", "U", color = 0xFF6A1B9A, lineWidth = 2.5f)),
    )
}

/** 简谐运动：位移/速度/加速度三曲线 */
private fun shmTemplate(): PlotContent {
    val n = 200
    val omega = 2.0
    val xs = DoubleArray(n) { i -> i * 4 * PI / (n - 1) }
    val disp = DoubleArray(n) { i -> cos(omega * xs[i]) }
    val vel = DoubleArray(n) { i -> -omega * sin(omega * xs[i]) }
    val acc = DoubleArray(n) { i -> -omega * omega * cos(omega * xs[i]) }
    return PlotContent(
        title = "简谐运动",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("值"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("disp", PlotColumnType.Numeric, disp),
            PlotColumn("vel", PlotColumnType.Numeric, vel),
            PlotColumn("acc", PlotColumnType.Numeric, acc),
        ),
        series = listOf(
            PlotSeries("位移", "t", "disp", color = 0xFF1565C0, lineWidth = 2.5f),
            PlotSeries("速度", "t", "vel", color = 0xFF388E3C, lineWidth = 2f, dashPattern = listOf(5f, 3f)),
            PlotSeries("加速度", "t", "acc", color = 0xFFD32F2F, lineWidth = 2f, dashPattern = listOf(2f, 3f)),
        ),
    )
}

/** 牛顿冷却：T(t) = T_env + (T0-T_env)·e^(-kt) */
private fun newtonCoolingTemplate(): PlotContent {
    val n = 100
    val tEnv = 20.0
    val t0 = 90.0
    val k = 0.15
    val xs = DoubleArray(n) { i -> i * 30.0 / (n - 1) }
    val ys = DoubleArray(n) { i -> tEnv + (t0 - tEnv) * exp(-k * xs[i]) }
    val env = DoubleArray(n) { _ -> tEnv }
    return PlotContent(
        title = "牛顿冷却定律",
        xAxis = PlotAxis("t (min)"), yAxis = PlotAxis("T (°C)"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("T", PlotColumnType.Numeric, ys),
            PlotColumn("env", PlotColumnType.Numeric, env),
        ),
        series = listOf(
            PlotSeries("T(t)", "t", "T", color = 0xFFE64A19, lineWidth = 2.5f),
            PlotSeries("环境温度", "t", "env", color = 0xFF9E9E9E, lineWidth = 1.2f, dashPattern = listOf(4f, 3f)),
        ),
    )
}

/** 奈奎斯特图：一阶系统 G(jω) = 1/(1+jωT)，T=1 */
private fun nyquistTemplate(): PlotContent {
    val n = 200
    val T = 1.0
    val ws = DoubleArray(n) { i -> i * 10.0 / (n - 1) }
    val re = DoubleArray(n) { i -> 1.0 / (1 + (ws[i] * T).let { it * it }) }
    val im = DoubleArray(n) { i -> -ws[i] * T / (1 + (ws[i] * T).let { it * it }) }
    return PlotContent(
        title = "奈奎斯特图",
        xAxis = PlotAxis("Re"), yAxis = PlotAxis("Im"),
        columns = listOf(
            PlotColumn("re", PlotColumnType.Numeric, re),
            PlotColumn("im", PlotColumnType.Numeric, im),
        ),
        series = listOf(PlotSeries("G(jω)", "re", "im", color = 0xFF1565C0, lineWidth = 2.5f)),
    )
}

/** 波德图：幅频 20log|G(jω)|，G=1/(1+jωT)，T=1，log10 ω */
private fun bodeTemplate(): PlotContent {
    val n = 200
    val T = 1.0
    val xs = DoubleArray(n) { i -> -2.0 + 4.0 * i / (n - 1) }  // log10 ω
    val ws = DoubleArray(n) { i -> 10.0.pow(xs[i]) }
    val mag = DoubleArray(n) { i ->
        val denom = 1 + (ws[i] * T).let { it * it }
        20 * log10(1.0 / sqrt(denom))
    }
    return PlotContent(
        title = "波德图（幅频）",
        xAxis = PlotAxis("log₁₀ ω", scale = PlotAxisScale.Log10),
        yAxis = PlotAxis("|G| (dB)"),
        columns = listOf(
            PlotColumn("w", PlotColumnType.Numeric, ws),
            PlotColumn("mag", PlotColumnType.Numeric, mag),
        ),
        series = listOf(PlotSeries("|G(jω)|", "w", "mag", color = 0xFF1976D2, lineWidth = 2.5f)),
    )
}

/** 阶跃响应：一阶 vs 二阶系统对比 */
private fun stepResponseTemplate(): PlotContent {
    val n = 200
    val xs = DoubleArray(n) { i -> i * 10.0 / (n - 1) }
    val firstOrder = DoubleArray(n) { i -> 1 - exp(-xs[i]) }
    val wn = 1.5
    val zeta = 0.4
    val wd = wn * sqrt(1 - zeta * zeta)
    val secondOrder = DoubleArray(n) { i ->
        1 - exp(-zeta * wn * xs[i]) / sqrt(1 - zeta * zeta) * sin(wd * xs[i] + atan(sqrt(1 - zeta * zeta) / zeta))
    }
    return PlotContent(
        title = "阶跃响应对比",
        xAxis = PlotAxis("t"), yAxis = PlotAxis("y(t)"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("y1", PlotColumnType.Numeric, firstOrder),
            PlotColumn("y2", PlotColumnType.Numeric, secondOrder),
        ),
        series = listOf(
            PlotSeries("一阶 τ=1", "t", "y1", color = 0xFF1565C0, lineWidth = 2.2f),
            PlotSeries("二阶 ζ=0.4 ωn=1.5", "t", "y2", color = 0xFFD32F2F, lineWidth = 2.2f, dashPattern = listOf(5f, 3f)),
        ),
    )
}

/** 磁滞回线：铁磁材料 B-H，简化模型 */
private fun hysteresisTemplate(): PlotContent {
    val n = 400
    val xs = DoubleArray(n) { i -> -5.0 + 10.0 * i / (n - 1) }  // H
    val bs = 0.8
    val hc = 1.5
    val ys = DoubleArray(n) { i ->
        val h = xs[i]
        // 分上下分支：先递增再递减模拟回线
        val phase = i.toDouble() / (n - 1)
        val branch = if (phase < 0.5) 1.0 else -1.0
        bs * tanh((h + branch * hc) / 1.2)
    }
    return PlotContent(
        title = "磁滞回线",
        xAxis = PlotAxis("H (A/m)"), yAxis = PlotAxis("B (T)"),
        columns = listOf(
            PlotColumn("H", PlotColumnType.Numeric, xs),
            PlotColumn("B", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("B-H 曲线", "H", "B", color = 0xFF6A1B9A, lineWidth = 2f)),
    )
}

/** Weibull 分布 PDF：f(x) = (k/λ)(x/λ)^(k-1)·e^(-(x/λ)^k)，k=2, λ=1 */
private fun weibullTemplate(): PlotContent {
    val n = 200
    val k = 2.0
    val lambda = 1.0
    val xs = DoubleArray(n) { i -> 0.01 + 3.5 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val xr = xs[i] / lambda
        (k / lambda) * xr.pow(k - 1) * exp(-xr.pow(k))
    }
    return PlotContent(
        title = "Weibull 分布 (k=2, λ=1)",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("f(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("PDF", "x", "y", color = 0xFF00838F, lineWidth = 2.5f)),
    )
}

/** 指数分布 PDF：f(x) = λ·e^(-λx)，λ=1 */
private fun exponentialTemplate(): PlotContent {
    val n = 200
    val lambda = 1.0
    val xs = DoubleArray(n) { i -> 0.01 + 5.0 * i / (n - 1) }
    val ys = DoubleArray(n) { i -> lambda * exp(-lambda * xs[i]) }
    return PlotContent(
        title = "指数分布 (λ=1)",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("f(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("PDF", "x", "y", color = 0xFFE64A19, lineWidth = 2.5f)),
    )
}

/** Poisson 分布 PMF：P(k) = λ^k·e^(-λ)/k!，λ=4 */
private fun poissonTemplate(): PlotContent {
    val lambda = 4.0
    val n = 16
    val ks = DoubleArray(n) { i -> i.toDouble() }
    val pmf = DoubleArray(n) { i ->
        var logFact = 0.0
        for (j in 2..i) logFact += ln(j.toDouble())
        exp(i * ln(lambda) - lambda - logFact)
    }
    return PlotContent(
        title = "Poisson 分布 (λ=4)",
        xAxis = PlotAxis("k"), yAxis = PlotAxis("P(k)"),
        columns = listOf(
            PlotColumn("k", PlotColumnType.Numeric, ks),
            PlotColumn("p", PlotColumnType.Numeric, pmf),
        ),
        series = listOf(PlotSeries("PMF", "k", "p",
            type = PlotSeriesType.BarPlot,
            color = 0xFF558B2F, lineWidth = 2f)),
    )
}

/** 对数正态分布 PDF：f(x) = 1/(xσ√2π)·exp(-(ln x - μ)²/(2σ²))，μ=0, σ=0.5 */
private fun logNormalTemplate(): PlotContent {
    val n = 200
    val mu = 0.0
    val sigma = 0.5
    val xs = DoubleArray(n) { i -> 0.02 + 3.5 * i / (n - 1) }
    val ys = DoubleArray(n) { i ->
        val lx = ln(xs[i])
        1.0 / (xs[i] * sigma * sqrt(2 * PI)) * exp(-((lx - mu).let { it * it }) / (2 * sigma * sigma))
    }
    return PlotContent(
        title = "对数正态分布 (μ=0, σ=0.5)",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("f(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("PDF", "x", "y", color = 0xFF6A1B9A, lineWidth = 2.5f)),
    )
}

/** Beta 分布 PDF：f(x) = x^(α-1)·(1-x)^(β-1)/B(α,β)，α=2, β=5 */
private fun betaTemplate(): PlotContent {
    val n = 200
    val alpha = 2.0
    val beta = 5.0
    val xs = DoubleArray(n) { i -> 0.005 + 0.99 * i / (n - 1) }
    // B(α,β) = Γ(α)Γ(β)/Γ(α+β)，用 Lanczos 近似或对数 Gamma
    val logB = logGamma(alpha) + logGamma(beta) - logGamma(alpha + beta)
    val ys = DoubleArray(n) { i ->
        val x = xs[i]
        exp((alpha - 1) * ln(x) + (beta - 1) * ln(1 - x) - logB)
    }
    return PlotContent(
        title = "Beta 分布 (α=2, β=5)",
        xAxis = PlotAxis("x"), yAxis = PlotAxis("f(x)"),
        columns = listOf(
            PlotColumn("x", PlotColumnType.Numeric, xs),
            PlotColumn("y", PlotColumnType.Numeric, ys),
        ),
        series = listOf(PlotSeries("PDF", "x", "y", color = 0xFFC2185B, lineWidth = 2.5f)),
    )
}

/** 移动平均：价格 + MA5 + MA20 */
private fun movingAverageTemplate(): PlotContent {
    val rng = java.util.Random(7L)
    val n = 60
    val prices = DoubleArray(n) { i ->
        100.0 + i * 0.5 + (rng.nextDouble() - 0.5) * 6
    }
    val xs = DoubleArray(n) { i -> i.toDouble() }
    val ma5 = DoubleArray(n) { i ->
        if (i < 4) prices[i]
        else (0..4).sumOf { prices[i - it] } / 5.0
    }
    val ma20 = DoubleArray(n) { i ->
        if (i < 19) prices[i]
        else (0..19).sumOf { prices[i - it] } / 20.0
    }
    return PlotContent(
        title = "移动平均线",
        xAxis = PlotAxis("日"), yAxis = PlotAxis("价格"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("price", PlotColumnType.Numeric, prices),
            PlotColumn("ma5", PlotColumnType.Numeric, ma5),
            PlotColumn("ma20", PlotColumnType.Numeric, ma20),
        ),
        series = listOf(
            PlotSeries("价格", "t", "price", color = 0xFF455A64, lineWidth = 1.5f,
                showMarker = true, marker = PlotMarker.Circle, markerSize = 3f, fillMarker = true),
            PlotSeries("MA5", "t", "ma5", color = 0xFFE64A19, lineWidth = 2f),
            PlotSeries("MA20", "t", "ma20", color = 0xFF1565C0, lineWidth = 2f, dashPattern = listOf(5f, 3f)),
        ),
    )
}

/** 布林带：价格 + MA20 ± 2σ */
private fun bollingerTemplate(): PlotContent {
    val rng = java.util.Random(11L)
    val n = 60
    val prices = DoubleArray(n) { i ->
        50.0 + i * 0.3 + (rng.nextDouble() - 0.5) * 4
    }
    val xs = DoubleArray(n) { i -> i.toDouble() }
    val ma = DoubleArray(n) { i ->
        if (i < 19) prices[i]
        else (0..19).sumOf { prices[i - it] } / 20.0
    }
    val upper = DoubleArray(n) { i ->
        if (i < 19) prices[i]
        else {
            val m = ma[i]
            val variance = (0..19).sumOf { (prices[i - it] - m).let { x -> x * x } } / 20.0
            m + 2 * sqrt(variance)
        }
    }
    val lower = DoubleArray(n) { i ->
        if (i < 19) prices[i]
        else {
            val m = ma[i]
            val variance = (0..19).sumOf { (prices[i - it] - m).let { x -> x * x } } / 20.0
            m - 2 * sqrt(variance)
        }
    }
    return PlotContent(
        title = "布林带",
        xAxis = PlotAxis("日"), yAxis = PlotAxis("价格"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, xs),
            PlotColumn("price", PlotColumnType.Numeric, prices),
            PlotColumn("ma", PlotColumnType.Numeric, ma),
            PlotColumn("upper", PlotColumnType.Numeric, upper),
            PlotColumn("lower", PlotColumnType.Numeric, lower),
        ),
        series = listOf(
            PlotSeries("价格", "t", "price", color = 0xFF1976D2, lineWidth = 1.8f),
            PlotSeries("MA20", "t", "ma", color = 0xFFE64A19, lineWidth = 1.5f, dashPattern = listOf(4f, 3f)),
            PlotSeries("上轨", "t", "upper", color = 0xFF9E9E9E, lineWidth = 1.2f, dashPattern = listOf(3f, 2f)),
            PlotSeries("下轨", "t", "lower", color = 0xFF9E9E9E, lineWidth = 1.2f, dashPattern = listOf(3f, 2f)),
        ),
    )
}

/** 收益率曲线：国债期限结构（1M~30Y） */
private fun yieldCurveTemplate(): PlotContent {
    // 期限（年）：1M, 3M, 6M, 1Y, 2Y, 5Y, 10Y, 30Y
    val maturities = doubleArrayOf(1.0 / 12, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0, 30.0)
    val yields = doubleArrayOf(1.8, 2.0, 2.2, 2.5, 2.7, 3.0, 3.3, 3.9)
    return PlotContent(
        title = "收益率曲线",
        xAxis = PlotAxis("期限 (年)", scale = PlotAxisScale.Log10),
        yAxis = PlotAxis("收益率 (%)"),
        columns = listOf(
            PlotColumn("t", PlotColumnType.Numeric, maturities),
            PlotColumn("y", PlotColumnType.Numeric, yields),
        ),
        series = listOf(PlotSeries("国债收益率", "t", "y",
            color = 0xFF388E3C, lineWidth = 2.5f,
            showMarker = true, marker = PlotMarker.Circle, markerSize = 6f, fillMarker = true)),
    )
}

/** Lanczos 近似 log Gamma */
private fun logGamma(x: Double): Double {
    if (x < 0.5) {
        // 反射公式：Γ(x)Γ(1-x) = π/sin(πx)
        return ln(PI / sin(PI * x)) - logGamma(1 - x)
    }
    val g = 7.0
    val c = doubleArrayOf(
        0.99999999999980993,
        676.5203681218851,
        -1259.1392167224028,
        771.32342877765313,
        -176.61502916214059,
        12.507343278686905,
        -0.13857109526572012,
        9.9843695780195716e-6,
        1.5056327351493116e-7,
    )
    var xAdj = x - 1.0
    var a = c[0]
    val t = xAdj + g + 0.5
    for (i in 1 until c.size) {
        a += c[i] / (xAdj + i)
    }
    return 0.5 * ln(2 * PI) + (xAdj + 0.5) * ln(t) - t + ln(a)
}
