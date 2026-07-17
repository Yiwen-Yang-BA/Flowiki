package com.feng.suixinji.ui.plot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint as NativePaint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 图表渲染引擎 — 纯 Kotlin/Compose Canvas 实现，移植自 LabPlot XYCurve/CartesianPlot 渲染管线。
 *
 * 渲染管线（对齐 LabPlot XYCurvePrivate::retransform）：
 *   1. 提取逻辑点（recalc）— 从 PlotColumn 取 (x, y) 对，跳过 NaN
 *   2. 计算数据范围（autoRange）— 自动求 xMin/xMax/yMin/yMax
 *   3. 创建尺度变换器（PlotScale.create）— 5 种尺度
 *   4. 生成刻度（PlotTickSet.generate）— nice numbers 算法
 *   5. 逻辑→屏幕变换（calculateScenePoints）— 用 PlotScale.map
 *   6. 渲染网格 → 轴 → 刻度标签 → 系列（连线 + 符号）
 *
 * LineType 12 种语义（对齐 LabPlot XYCurve::LineType）：
 *   - NoLine/Line：不画/直线
 *   - StartHorizontal/Vertical：阶跃起始水平/垂直
 *   - MidpointHorizontal/Vertical：中点阶跃
 *   - Segments2/3：每 2/3 点一段
 *   - SplineCubicNatural/Periodic：三次样条（自然/周期）
 *   - SplineAkimaNatural/Periodic：Akima 样条（自然/周期）
 */
object PlotEngine {

    /**
     * 渲染上下文 — 包含尺度、数据范围、屏幕矩形。
     * 一次渲染中所有系列共享同一上下文。
     */
    data class RenderContext(
        val xScale: PlotScale,
        val yScale: PlotScale,
        val dataRect: Rect,
        val xTicks: PlotTickSet,
        val yTicks: PlotTickSet,
        val xMin: Double,
        val xMax: Double,
        val yMin: Double,
        val yMax: Double,
        /** 整块画布矩形（标题画在 dataRect 之外、canvasRect 之内） */
        val canvasRect: Rect = dataRect,
        /** 刻度文字大小（随画布尺寸自适应，预览卡片用小字号） */
        val labelTextSize: Float = 22f,
    )

    /**
     * 分析结果缓存：PlotElementContent 每帧都会重建上下文并渲染，
     * 非线性拟合/FFT 这类计算不能每帧跑两遍（范围计算 + 叠加渲染各一次）。
     * key 用 (analysis, content)，PlotColumn 已实现深度 equals。
     */
    private val analysisCache = object : LinkedHashMap<Pair<PlotAnalysis, PlotContent>, AnalysisOutput?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<PlotAnalysis, PlotContent>, AnalysisOutput?>) = size > 24
    }

    @Synchronized
    private fun computeAnalysisCached(analysis: PlotAnalysis, content: PlotContent): AnalysisOutput? {
        val key = analysis to content
        if (analysisCache.containsKey(key)) return analysisCache[key]
        val output = runCatching { PlotAnalysisEngine.compute(analysis, content) }.getOrNull()
        analysisCache[key] = output
        return output
    }

    /**
     * 构建渲染上下文：根据 [content] 的轴配置和数据范围创建尺度与刻度。
     *
     * @param content    图表内容
     * @param canvasRect 画布像素矩形（屏幕坐标）
     * @param padding    内边距（像素，留给轴标签）
     */
    fun buildContext(
        content: PlotContent,
        canvasRect: Rect,
        @Suppress("UNUSED_PARAMETER") padding: Float = 40f,
    ): RenderContext {
        // 1. 计算数据范围：按系列类型聚合（直方图看分箱、KDE 看密度曲线、箱线图看须线…），
        //    并把分析叠加的输出也并入 —— 否则 KDE/拟合曲线会落在自动范围之外被裁掉。
        val allX = mutableListOf<Double>()
        val allY = mutableListOf<Double>()
        for (series in content.series) {
            if (!series.visible || series.type == PlotSeriesType.Formula) continue
            accumulateSeriesRange(series, content, allX, allY)
        }
        for (analysis in content.analyses) {
            computeAnalysisCached(analysis, content)?.points?.forEach { (x, y) ->
                if (x.isFinite() && y.isFinite()) { allX.add(x); allY.add(y) }
            }
        }
        // 函数系列最后处理：默认取其它系列的 x 范围（或轴设置），再采样得 y 范围
        for (series in content.series) {
            if (!series.visible || series.type != PlotSeriesType.Formula) continue
            val lo = content.xAxis.min ?: (allX.minOrNull() ?: 0.0)
            val hi = content.xAxis.max ?: (allX.maxOrNull() ?: 10.0)
            val span = if (hi - lo > 1e-12) hi to lo else (lo + 10.0) to lo
            val fn = runCatching { PlotExpression.compile(series.expression) }.getOrNull() ?: continue
            allX.add(span.second); allX.add(span.first)
            for (i in 0..64) {
                val x = span.second + (span.first - span.second) * i / 64.0
                val y = runCatching { fn(x) }.getOrDefault(Double.NaN)
                if (y.isFinite()) allY.add(y)
            }
        }
        val dataXMin = content.xAxis.min ?: (allX.minOrNull() ?: 0.0)
        val dataXMax = content.xAxis.max ?: (allX.maxOrNull() ?: 1.0)
        val dataYMin = content.yAxis.min ?: (allY.minOrNull() ?: 0.0)
        val dataYMax = content.yAxis.max ?: (allY.maxOrNull() ?: 1.0)
        // 自动范围留 4% 呼吸边距（仅线性尺度、且未手动指定时）
        val xPad = if (content.xAxis.scale == PlotAxisScale.Linear && content.xAxis.min == null && content.xAxis.max == null)
            (dataXMax - dataXMin) * 0.04 else 0.0
        val yPad = if (content.yAxis.scale == PlotAxisScale.Linear && content.yAxis.min == null && content.yAxis.max == null)
            (dataYMax - dataYMin) * 0.05 else 0.0
        // 防止退化区间
        val xMin = if (abs(dataXMax - dataXMin) < 1e-12) dataXMin - 1.0 else dataXMin - xPad
        val xMax = if (abs(dataXMax - dataXMin) < 1e-12) dataXMin + 1.0 else dataXMax + xPad
        val yMin = if (abs(dataYMax - dataYMin) < 1e-12) dataYMin - 1.0 else dataYMin - yPad
        val yMax = if (abs(dataYMax - dataYMin) < 1e-12) dataYMin + 1.0 else dataYMax + yPad

        // 2. 生成刻度（先于边距：左边距取决于 Y 刻度文字的实际宽度）
        val xTicks = PlotTickSet.generate(content.xAxis.scale, xMin, xMax, majorCount = 6, minorCount = 1)
        val yTicks = PlotTickSet.generate(content.yAxis.scale, yMin, yMax, majorCount = 6, minorCount = 1)

        // 3. 数据矩形：边距按刻度文字实测 + 标题占位（修"标题/刻度被截断"）
        val compact = canvasRect.width < 460f || canvasRect.height < 340f
        val labelSize = if (compact) 17f else 22f
        val titleSize = labelSize * 1.35f
        val measure = NativePaint().apply { textSize = labelSize }
        val yLabelWidth = yTicks.labels.maxOfOrNull { measure.measureText(it) } ?: 0f
        var top = canvasRect.top + 10f +
            (if (content.title.isNotBlank()) titleSize + 10f else 0f) +
            (if (content.subtitle.isNotBlank()) labelSize + 6f else 0f)
        var left = canvasRect.left + yLabelWidth + 14f
        var bottom = canvasRect.bottom - (labelSize + 12f)
        var right = canvasRect.right - 12f
        // 画布太小时防止绘图区塌缩：保证至少占画布的一半
        if (right - left < canvasRect.width * 0.45f) {
            left = canvasRect.left + canvasRect.width * 0.3f
            right = canvasRect.right - canvasRect.width * 0.05f
        }
        if (bottom - top < canvasRect.height * 0.4f) {
            top = canvasRect.top + canvasRect.height * 0.28f
            bottom = canvasRect.bottom - canvasRect.height * 0.12f
        }
        val dataRect = Rect(left, top, right, bottom)

        // 4. 创建尺度变换器（Y 轴屏幕坐标向下，所以 sceneStart = bottom, sceneEnd = top）
        val xScale = PlotScale.create(content.xAxis.scale, xMin, xMax, dataRect.left.toDouble(), dataRect.right.toDouble())
        val yScale = PlotScale.create(content.yAxis.scale, yMin, yMax, dataRect.bottom.toDouble(), dataRect.top.toDouble())

        return RenderContext(xScale, yScale, dataRect, xTicks, yTicks, xMin, xMax, yMin, yMax, canvasRect, labelSize)
    }

    /** 系列在自动范围计算中的贡献 — 按类型聚合派生几何（分箱/密度/分位数/须线）。 */
    private fun accumulateSeriesRange(
        series: PlotSeries,
        content: PlotContent,
        allX: MutableList<Double>,
        allY: MutableList<Double>,
    ) {
        when (series.type) {
            PlotSeriesType.Histogram -> {
                val data = seriesSampleData(series, content) ?: return
                val (edges, counts) = PlotStats.histogram(
                    data, series.histBinning, series.histBinCount, series.histBinWidth, series.histNormalization,
                )
                if (edges.isEmpty()) return
                allX.add(edges.first()); allX.add(edges.last())
                allY.add(0.0); counts.forEach { allY.add(it) }
            }
            PlotSeriesType.KDE -> {
                val data = seriesSampleData(series, content) ?: return
                val (xs, ys) = PlotStats.kde(data, 0.0, 100)
                xs.forEach { allX.add(it) }
                allY.add(0.0); ys.forEach { allY.add(it) }
            }
            PlotSeriesType.QQPlot -> {
                val data = seriesSampleData(series, content) ?: return
                val (theoretical, sample) = PlotStats.qqPlot(data)
                theoretical.forEach { allX.add(it) }
                sample.forEach { allY.add(it) }
            }
            PlotSeriesType.BoxPlot -> {
                val groups = boxGroups(series, content)
                for ((x, values) in groups) {
                    allX.add(x - 0.6); allX.add(x + 0.6)
                    val stats = PlotStats.boxPlot(values.toDoubleArray())
                    allY.add(stats.lowerWhisker); allY.add(stats.upperWhisker)
                    stats.outliers.forEach { allY.add(it) }
                }
            }
            PlotSeriesType.BarPlot, PlotSeriesType.Lollipop -> {
                val pts = seriesXY(series, content)
                if (pts.isEmpty()) return
                val gap = barSlotWidth(pts.map { it.first })
                pts.forEach { (x, y) -> allX.add(x - gap * 0.6); allX.add(x + gap * 0.6); allY.add(y) }
                allY.add(0.0)
            }
            else -> {
                seriesXY(series, content).forEach { (x, y) -> allX.add(x); allY.add(y) }
            }
        }
    }

    /** 单列样本数据（直方图/KDE/QQ）：优先 y 列，退回 x 列。 */
    private fun seriesSampleData(series: PlotSeries, content: PlotContent): DoubleArray? {
        val col = content.columnByName(series.yColumnName) ?: content.columnByName(series.xColumnName) ?: return null
        val data = col.numericValues().filter { it.isFinite() }.toDoubleArray()
        return data.takeIf { it.size >= 2 }
    }

    /** (x, y) 有效点对。 */
    private fun seriesXY(series: PlotSeries, content: PlotContent): List<Pair<Double, Double>> {
        val xs = content.columnByName(series.xColumnName)?.numericValues() ?: return emptyList()
        val ys = content.columnByName(series.yColumnName)?.numericValues() ?: return emptyList()
        val n = min(xs.size, ys.size)
        val result = ArrayList<Pair<Double, Double>>(n)
        for (i in 0 until n) {
            if (xs[i].isFinite() && ys[i].isFinite()) result.add(xs[i] to ys[i])
        }
        return result
    }

    /** 箱线图分组：按 x 列的取值分组 y 值；无 x 列时全部归一组（x=0）。 */
    private fun boxGroups(series: PlotSeries, content: PlotContent): List<Pair<Double, List<Double>>> {
        val ys = content.columnByName(series.yColumnName)?.numericValues()
            ?: content.columnByName(series.xColumnName)?.numericValues() ?: return emptyList()
        val xs = content.columnByName(series.xColumnName)?.numericValues()
        val groups = LinkedHashMap<Double, MutableList<Double>>()
        if (xs == null || content.columnByName(series.xColumnName) == content.columnByName(series.yColumnName)) {
            groups[0.0] = ys.filter { it.isFinite() }.toMutableList()
        } else {
            val n = min(xs.size, ys.size)
            for (i in 0 until n) {
                if (xs[i].isFinite() && ys[i].isFinite()) {
                    groups.getOrPut(xs[i]) { mutableListOf() }.add(ys[i])
                }
            }
        }
        return groups.entries.filter { it.value.size >= 2 }.sortedBy { it.key }.map { it.key to it.value }
    }

    /** 柱状/棒棒糖的槽宽：相邻 x 最小间距（单点时为 1）。 */
    private fun barSlotWidth(xs: List<Double>): Double {
        val sorted = xs.distinct().sorted()
        if (sorted.size < 2) return 1.0
        var minGap = Double.MAX_VALUE
        for (i in 1 until sorted.size) minGap = min(minGap, sorted[i] - sorted[i - 1])
        return if (minGap.isFinite() && minGap > 0) minGap else 1.0
    }

    /**
     * 渲染整张图表（网格 + 轴 + 系列 + 分析叠加 + 标题）。
     */
    fun DrawScope.render(content: PlotContent, ctx: RenderContext) {
        renderGrid(ctx)
        renderAxes(ctx)
        renderTickLabels(ctx)
        // 数据内容裁剪到绘图区：曲线/柱体越界不再画到轴外
        clipRect(ctx.dataRect.left, ctx.dataRect.top, ctx.dataRect.right, ctx.dataRect.bottom) {
            for (series in content.series) {
                renderSeries(series, content, ctx)
            }
            // 分析叠加（拟合曲线、平滑曲线等）— 渲染在原始系列之上
            for (analysis in content.analyses) {
                renderAnalysis(analysis, content, ctx)
            }
        }
        renderTitle(content, ctx)
    }

    // -------------------------------------------------------------------------
    // 网格 + 轴 + 刻度标签
    // -------------------------------------------------------------------------

    /** 渲染网格线（对应 LabPlot CartesianPlot 的 grid） */
    private fun DrawScope.renderGrid(ctx: RenderContext) {
        val gridColor = Color(0xFFE3E5E8)
        // 垂直网格（X 主刻度）
        for (x in ctx.xTicks.major) {
            val sx = ctx.xScale.map(x).toFloat()
            if (sx in ctx.dataRect.left..ctx.dataRect.right) {
                drawLine(gridColor, Offset(sx, ctx.dataRect.top), Offset(sx, ctx.dataRect.bottom), 1f)
            }
        }
        // 水平网格（Y 主刻度）
        for (y in ctx.yTicks.major) {
            val sy = ctx.yScale.map(y).toFloat()
            if (sy in ctx.dataRect.top..ctx.dataRect.bottom) {
                drawLine(gridColor, Offset(ctx.dataRect.left, sy), Offset(ctx.dataRect.right, sy), 1f)
            }
        }
    }

    /** 渲染坐标轴边框（4 条边） */
    private fun DrawScope.renderAxes(ctx: RenderContext) {
        val axisColor = Color(0xFF5F6368)
        val strokeWidth = 1.5f
        with(ctx.dataRect) {
            drawLine(axisColor, Offset(left, top), Offset(right, top), strokeWidth)
            drawLine(axisColor, Offset(left, bottom), Offset(right, bottom), strokeWidth)
            drawLine(axisColor, Offset(left, top), Offset(left, bottom), strokeWidth)
            drawLine(axisColor, Offset(right, top), Offset(right, bottom), strokeWidth)
        }
    }

    /** 渲染刻度标签（X 轴底部 + Y 轴左侧） */
    private fun DrawScope.renderTickLabels(ctx: RenderContext) {
        val labelColor = Color(0xFF202124)
        val labelTextSize = ctx.labelTextSize
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val paint = NativePaint().apply {
            color = labelColor.toArgb()
            textSize = labelTextSize
            textAlign = NativePaint.Align.CENTER
            isAntiAlias = true
        }
        // X 轴标签（底部）
        for ((i, x) in ctx.xTicks.major.withIndex()) {
            val sx = ctx.xScale.map(x).toFloat()
            val label = ctx.xTicks.labels.getOrNull(i) ?: continue
            if (sx in ctx.dataRect.left..ctx.dataRect.right) {
                nativeCanvas.drawText(
                    label, sx, ctx.dataRect.bottom + labelTextSize + 6f, paint
                )
            }
        }
        // Y 轴标签（左侧，右对齐）
        paint.textAlign = NativePaint.Align.RIGHT
        for ((i, y) in ctx.yTicks.major.withIndex()) {
            val sy = ctx.yScale.map(y).toFloat()
            val label = ctx.yTicks.labels.getOrNull(i) ?: continue
            if (sy in ctx.dataRect.top..ctx.dataRect.bottom) {
                nativeCanvas.drawText(
                    label, ctx.dataRect.left - 8f, sy + labelTextSize / 3f, paint
                )
            }
        }
    }

    /** 渲染标题（顶部居中，画在 canvasRect 顶部预留区内，不再溢出被裁） */
    private fun DrawScope.renderTitle(content: PlotContent, ctx: RenderContext) {
        if (content.title.isBlank()) return
        val titleColor = Color(0xFF1C1B1F)
        val titleSize = ctx.labelTextSize * 1.35f
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val paint = NativePaint().apply {
            color = titleColor.toArgb()
            textSize = titleSize
            textAlign = NativePaint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
        }
        val cx = (ctx.dataRect.left + ctx.dataRect.right) / 2f
        val cy = ctx.canvasRect.top + 8f + titleSize
        nativeCanvas.drawText(content.title, cx, cy, paint)
        if (content.subtitle.isNotBlank()) {
            paint.textSize = ctx.labelTextSize
            paint.isFakeBoldText = false
            nativeCanvas.drawText(content.subtitle, cx, cy + ctx.labelTextSize + 4f, paint)
        }
    }

    // -------------------------------------------------------------------------
    // 系列渲染（连线 + 符号）
    // -------------------------------------------------------------------------

    /** 散点家族：无论 showMarker 是否勾选都必须画标记，否则散点图为空。 */
    private val SCATTER_TYPES = setOf(
        PlotSeriesType.Scatter, PlotSeriesType.ScatterYError, PlotSeriesType.ScatterXYError,
    )

    /** 线+标记家族：连线之外始终画标记。 */
    private val LINE_SYMBOL_TYPES = setOf(
        PlotSeriesType.LineSymbol, PlotSeriesType.LineSymbol2, PlotSeriesType.LineSymbol3,
    )

    /**
     * 渲染一条系列 — 按系列类型分发。
     * 直方图/箱线/柱状/棒棒糖/KDE/QQ/函数系列各有专属几何，不能一律按"连线+符号"画。
     */
    private fun DrawScope.renderSeries(
        series: PlotSeries,
        content: PlotContent,
        ctx: RenderContext,
    ) {
        if (!series.visible) return
        when (series.type) {
            PlotSeriesType.Histogram -> return renderHistogramSeries(series, content, ctx)
            PlotSeriesType.BoxPlot -> return renderBoxSeries(series, content, ctx)
            PlotSeriesType.BarPlot -> return renderBarSeries(series, content, ctx)
            PlotSeriesType.Lollipop -> return renderLollipopSeries(series, content, ctx)
            PlotSeriesType.KDE -> return renderKdeSeries(series, content, ctx)
            PlotSeriesType.QQPlot -> return renderQQSeries(series, content, ctx)
            PlotSeriesType.Formula -> return renderFormulaSeries(series, ctx)
            else -> Unit
        }

        // 1. 提取有效逻辑点（跳过 NaN）— 对应 LabPlot recalc()
        val logicalPoints = seriesXY(series, content)
        if (logicalPoints.isEmpty()) return

        // 2. 逻辑→屏幕变换 — 对应 LabPlot calculateScenePoints()
        val scenePoints = logicalPoints.map { (x, y) ->
            Offset(ctx.xScale.map(x).toFloat(), ctx.yScale.map(y).toFloat())
        }

        val scatterFamily = series.type in SCATTER_TYPES

        // 3. 连线（散点家族默认不连线）
        if (series.lineType != PlotLineType.NoLine && !scatterFamily) {
            renderLine(series, logicalPoints, scenePoints, ctx)
        }

        // 4. 误差棒（散点误差家族）
        if (series.type == PlotSeriesType.ScatterYError || series.type == PlotSeriesType.ScatterXYError) {
            renderErrorBars(series, content, logicalPoints, ctx)
        }

        // 5. 符号：散点/线+标记家族恒画；其余按 showMarker
        if (series.showMarker || scatterFamily || series.type in LINE_SYMBOL_TYPES) {
            val markerColor = Color(series.color)
            val markerFillColor = if (series.fillMarker) markerColor.copy(alpha = 0.35f) else null
            with(PlotSymbols) {
                drawSymbols(
                    marker = series.marker,
                    centers = scenePoints,
                    sizePx = series.markerSize,
                    rotation = series.markerRotation,
                    strokeColor = markerColor,
                    fillColor = markerFillColor,
                    strokeWidth = series.markerStrokeWidth,
                )
            }
        }
    }

    /** 误差棒：y ± e 竖线加端帽（XYError 时同一误差列也作用于 x）。 */
    private fun DrawScope.renderErrorBars(
        series: PlotSeries,
        content: PlotContent,
        logicalPoints: List<Pair<Double, Double>>,
        ctx: RenderContext,
    ) {
        val errors = content.columnByName(series.errorColumnName)?.numericValues() ?: return
        val color = Color(series.color).copy(alpha = 0.8f)
        val cap = 5f
        for ((i, point) in logicalPoints.withIndex()) {
            val e = errors.getOrNull(i)?.takeIf { it.isFinite() && it > 0 } ?: continue
            val (x, y) = point
            val sx = ctx.xScale.map(x).toFloat()
            val top = Offset(sx, ctx.yScale.map(y + e).toFloat())
            val bottom = Offset(sx, ctx.yScale.map(y - e).toFloat())
            drawLine(color, top, bottom, 1.5f)
            drawLine(color, Offset(top.x - cap, top.y), Offset(top.x + cap, top.y), 1.5f)
            drawLine(color, Offset(bottom.x - cap, bottom.y), Offset(bottom.x + cap, bottom.y), 1.5f)
            if (series.type == PlotSeriesType.ScatterXYError) {
                val sy = ctx.yScale.map(y).toFloat()
                val leftPt = Offset(ctx.xScale.map(x - e).toFloat(), sy)
                val rightPt = Offset(ctx.xScale.map(x + e).toFloat(), sy)
                drawLine(color, leftPt, rightPt, 1.5f)
                drawLine(color, Offset(leftPt.x, leftPt.y - cap), Offset(leftPt.x, leftPt.y + cap), 1.5f)
                drawLine(color, Offset(rightPt.x, rightPt.y - cap), Offset(rightPt.x, rightPt.y + cap), 1.5f)
            }
        }
    }

    /** 直方图系列：真实柱体（分箱矩形），不是折线。 */
    private fun DrawScope.renderHistogramSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val data = seriesSampleData(series, content) ?: return
        val (edges, counts) = PlotStats.histogram(
            data, series.histBinning, series.histBinCount, series.histBinWidth, series.histNormalization,
        )
        if (counts.isEmpty()) return
        val color = Color(series.color)
        val baseline = ctx.yScale.map(0.0).toFloat()
        for (i in counts.indices) {
            val x0 = ctx.xScale.map(edges[i]).toFloat()
            val x1 = ctx.xScale.map(edges[i + 1]).toFloat()
            val yTop = ctx.yScale.map(counts[i]).toFloat()
            val rectTop = min(yTop, baseline)
            val rectH = abs(baseline - yTop)
            if (rectH <= 0f || x1 <= x0) continue
            drawRect(color.copy(alpha = 0.4f), Offset(x0, rectTop), Size(x1 - x0, rectH))
            drawRect(color, Offset(x0, rectTop), Size(x1 - x0, rectH), style = Stroke(width = 1.5f))
        }
    }

    /** 箱线图系列：按 x 分组的箱体 + 须线 + 离群点。 */
    private fun DrawScope.renderBoxSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val groups = boxGroups(series, content)
        if (groups.isEmpty()) return
        val color = Color(series.color)
        val slot = barSlotWidth(groups.map { it.first })
        val halfWidth = (slot * 0.3)
        for ((gx, values) in groups) {
            val stats = PlotStats.boxPlot(values.toDoubleArray())
            val cx = ctx.xScale.map(gx).toFloat()
            val xL = ctx.xScale.map(gx - halfWidth).toFloat()
            val xR = ctx.xScale.map(gx + halfWidth).toFloat()
            val yQ1 = ctx.yScale.map(stats.q1).toFloat()
            val yQ3 = ctx.yScale.map(stats.q3).toFloat()
            val yMed = ctx.yScale.map(stats.median).toFloat()
            val yLo = ctx.yScale.map(stats.lowerWhisker).toFloat()
            val yHi = ctx.yScale.map(stats.upperWhisker).toFloat()
            // 箱体
            drawRect(color.copy(alpha = 0.25f), Offset(xL, min(yQ1, yQ3)), Size(xR - xL, abs(yQ1 - yQ3)))
            drawRect(color, Offset(xL, min(yQ1, yQ3)), Size(xR - xL, abs(yQ1 - yQ3)), style = Stroke(width = 2f))
            // 中位数
            drawLine(color, Offset(xL, yMed), Offset(xR, yMed), 3f)
            // 须线 + 端帽
            drawLine(color, Offset(cx, yQ3), Offset(cx, yHi), 1.8f)
            drawLine(color, Offset(cx, yQ1), Offset(cx, yLo), 1.8f)
            val capHalf = (xR - xL) * 0.3f
            drawLine(color, Offset(cx - capHalf, yHi), Offset(cx + capHalf, yHi), 1.8f)
            drawLine(color, Offset(cx - capHalf, yLo), Offset(cx + capHalf, yLo), 1.8f)
            // 离群点
            for (outlier in stats.outliers) {
                drawCircle(color, radius = 3.5f, center = Offset(cx, ctx.yScale.map(outlier).toFloat()), style = Stroke(width = 1.5f))
            }
        }
    }

    /** 柱状图系列：从 y=0 起的实心柱。 */
    private fun DrawScope.renderBarSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val pts = seriesXY(series, content)
        if (pts.isEmpty()) return
        val color = Color(series.color)
        val slot = barSlotWidth(pts.map { it.first })
        val halfWidth = slot * series.barWidthFactor / 2.0
        val baseline = ctx.yScale.map(0.0).toFloat()
        for ((x, y) in pts) {
            val x0 = ctx.xScale.map(x - halfWidth).toFloat()
            val x1 = ctx.xScale.map(x + halfWidth).toFloat()
            val yTop = ctx.yScale.map(y).toFloat()
            val rectTop = min(yTop, baseline)
            val rectH = abs(baseline - yTop)
            if (rectH <= 0f || x1 <= x0) continue
            drawRect(color.copy(alpha = 0.55f), Offset(x0, rectTop), Size(x1 - x0, rectH))
            drawRect(color, Offset(x0, rectTop), Size(x1 - x0, rectH), style = Stroke(width = 1.5f))
        }
    }

    /** 棒棒糖系列：细杆 + 顶端圆点。 */
    private fun DrawScope.renderLollipopSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val pts = seriesXY(series, content)
        if (pts.isEmpty()) return
        val color = Color(series.color)
        val baseline = ctx.yScale.map(0.0).toFloat()
        for ((x, y) in pts) {
            val sx = ctx.xScale.map(x).toFloat()
            val sy = ctx.yScale.map(y).toFloat()
            drawLine(color.copy(alpha = 0.7f), Offset(sx, baseline), Offset(sx, sy), 2.5f)
            drawCircle(color, radius = max(series.markerSize, 4f), center = Offset(sx, sy))
        }
    }

    /** KDE 系列：核密度曲线 + 曲线下淡填充。 */
    private fun DrawScope.renderKdeSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val data = seriesSampleData(series, content) ?: return
        val (xs, ys) = PlotStats.kde(data, 0.0, 200)
        if (xs.isEmpty()) return
        val color = Color(series.color)
        val curve = xs.indices.map { i ->
            Offset(ctx.xScale.map(xs[i]).toFloat(), ctx.yScale.map(ys[i]).toFloat())
        }
        // 曲线下填充
        val baseline = ctx.yScale.map(0.0).toFloat()
        val fillPath = Path().apply {
            moveTo(curve.first().x, baseline)
            curve.forEach { lineTo(it.x, it.y) }
            lineTo(curve.last().x, baseline)
            close()
        }
        drawPath(fillPath, color.copy(alpha = 0.18f), style = Fill)
        drawPath(buildStraightPath(curve), color, style = Stroke(width = max(series.lineWidth, 2f), cap = StrokeCap.Round))
    }

    /** QQ 图系列：样本 vs 理论分位散点 + 过四分位的参考线。 */
    private fun DrawScope.renderQQSeries(series: PlotSeries, content: PlotContent, ctx: RenderContext) {
        val data = seriesSampleData(series, content) ?: return
        val (theoretical, sample) = PlotStats.qqPlot(data)
        if (theoretical.isEmpty()) return
        val color = Color(series.color)
        // 参考线：过样本与理论分布的 Q1/Q3（R qqline 口径）
        val desc = PlotStats.describe(data)
        val tQ1 = PlotStats.normalInverseCdf(0.25)
        val tQ3 = PlotStats.normalInverseCdf(0.75)
        if (desc.q3 > desc.q1) {
            val slope = (desc.q3 - desc.q1) / (tQ3 - tQ1)
            val intercept = desc.q1 - slope * tQ1
            val p0 = Offset(ctx.xScale.map(ctx.xMin).toFloat(), ctx.yScale.map(slope * ctx.xMin + intercept).toFloat())
            val p1 = Offset(ctx.xScale.map(ctx.xMax).toFloat(), ctx.yScale.map(slope * ctx.xMax + intercept).toFloat())
            drawLine(
                Color(0xFF9E9E9E), p0, p1, 1.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
            )
        }
        val centers = theoretical.indices.map { i ->
            Offset(ctx.xScale.map(theoretical[i]).toFloat(), ctx.yScale.map(sample[i]).toFloat())
        }
        with(PlotSymbols) {
            drawSymbols(
                marker = series.marker,
                centers = centers,
                sizePx = max(series.markerSize, 5f),
                rotation = 0f,
                strokeColor = color,
                fillColor = if (series.fillMarker) color.copy(alpha = 0.35f) else null,
                strokeWidth = series.markerStrokeWidth,
            )
        }
    }

    /** 函数系列：表达式在当前 x 范围内采样，NaN/Inf 断线。 */
    private fun DrawScope.renderFormulaSeries(series: PlotSeries, ctx: RenderContext) {
        val fn = runCatching { PlotExpression.compile(series.expression) }.getOrNull() ?: return
        val color = Color(series.color)
        val samples = 240
        val path = Path()
        var penDown = false
        for (i in 0..samples) {
            val x = ctx.xMin + (ctx.xMax - ctx.xMin) * i / samples
            val y = runCatching { fn(x) }.getOrDefault(Double.NaN)
            if (!y.isFinite()) { penDown = false; continue }
            val sx = ctx.xScale.map(x).toFloat()
            val sy = ctx.yScale.map(y).toFloat()
            if (!sx.isFinite() || !sy.isFinite()) { penDown = false; continue }
            if (penDown) path.lineTo(sx, sy) else { path.moveTo(sx, sy); penDown = true }
        }
        if (path.isEmpty) return
        val style = if (series.dashPattern.isNotEmpty()) {
            Stroke(width = series.lineWidth, pathEffect = PathEffect.dashPathEffect(series.dashPattern.toFloatArray()))
        } else Stroke(width = series.lineWidth, cap = StrokeCap.Round)
        drawPath(path, color, style = style)
    }

    // -------------------------------------------------------------------------
    // 分析叠加渲染（拟合曲线 / 平滑曲线 / 微积分 / 插值）
    // -------------------------------------------------------------------------

    /**
     * 渲染一条分析叠加 — 调用 [PlotAnalysisEngine] 计算，再绘制曲线。
     * 对应 LabPlot 中 XYFitCurve / XYSmoothCurve / XYIntegrationCurve 等叠加层。
     */
    private fun DrawScope.renderAnalysis(
        analysis: PlotAnalysis,
        content: PlotContent,
        ctx: RenderContext,
    ) {
        val output = computeAnalysisCached(analysis, content) ?: return
        if (output.points.isEmpty()) return

        // 逻辑 → 屏幕变换
        val scenePoints = output.points.map { (x, y) ->
            Offset(ctx.xScale.map(x).toFloat(), ctx.yScale.map(y).toFloat())
        }
        // 过滤 NaN/Inf 与远超绘图区的点（clipRect 已裁剪显示，这里防拉飞路径）
        val visible = scenePoints.filter {
            it.x.isFinite() && it.y.isFinite() &&
                it.x in ctx.dataRect.left - 200f..ctx.dataRect.right + 200f &&
                it.y in ctx.dataRect.top - 200f..ctx.dataRect.bottom + 200f
        }
        if (visible.isEmpty()) return

        val color = Color(output.color)

        // 纯散点型输出（QQ 等）：画标记而不是路径
        if (output.lineType == PlotLineType.NoLine || output.lineWidth <= 0f) {
            with(PlotSymbols) {
                drawSymbols(
                    marker = PlotMarker.Circle,
                    centers = visible,
                    sizePx = 6f,
                    rotation = 0f,
                    strokeColor = color,
                    fillColor = color.copy(alpha = 0.3f),
                    strokeWidth = 1.5f,
                )
            }
            return
        }

        // 按输出声明的连线类型构路径（直方图输出是阶梯线）
        val path = when (output.lineType) {
            PlotLineType.StartHorizontal -> buildStepPath(visible, startHorizontal = true, midpoint = false)
            PlotLineType.StartVertical -> buildStepPath(visible, startHorizontal = false, midpoint = false)
            PlotLineType.MidpointHorizontal -> buildStepPath(visible, startHorizontal = true, midpoint = true)
            PlotLineType.MidpointVertical -> buildStepPath(visible, startHorizontal = false, midpoint = true)
            else -> buildStraightPath(visible)
        }
        if (path.isEmpty) return

        val style = if (output.dashPattern.isNotEmpty()) {
            Stroke(
                width = output.lineWidth,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(output.dashPattern.toFloatArray()),
            )
        } else {
            Stroke(width = output.lineWidth, cap = StrokeCap.Round)
        }
        drawPath(path, color = color, style = style)
    }

    /**
     * 渲染连线 — 12 种 LineType 分发。
     * 对应 LabPlot XYCurvePrivate::updateLines()。
     */
    private fun DrawScope.renderLine(
        series: PlotSeries,
        logicalPoints: List<Pair<Double, Double>>,
        scenePoints: List<Offset>,
        ctx: RenderContext,
    ) {
        val color = Color(series.color)
        val strokeWidth = series.lineWidth
        val path = when (series.lineType) {
            PlotLineType.NoLine -> return
            PlotLineType.Line -> buildStraightPath(scenePoints)
            PlotLineType.StartHorizontal -> buildStepPath(scenePoints, startHorizontal = true, midpoint = false)
            PlotLineType.StartVertical -> buildStepPath(scenePoints, startHorizontal = false, midpoint = false)
            PlotLineType.MidpointHorizontal -> buildStepPath(scenePoints, startHorizontal = true, midpoint = true)
            PlotLineType.MidpointVertical -> buildStepPath(scenePoints, startHorizontal = false, midpoint = true)
            PlotLineType.Segments2 -> buildSegmentPath(scenePoints, segmentSize = 2)
            PlotLineType.Segments3 -> buildSegmentPath(scenePoints, segmentSize = 3)
            PlotLineType.SplineCubicNatural -> buildSplinePath(logicalPoints, ctx, splineType = SplineType.CubicNatural)
            PlotLineType.SplineCubicPeriodic -> buildSplinePath(logicalPoints, ctx, splineType = SplineType.CubicPeriodic)
            PlotLineType.SplineAkimaNatural -> buildSplinePath(logicalPoints, ctx, splineType = SplineType.AkimaNatural)
            PlotLineType.SplineAkimaPeriodic -> buildSplinePath(logicalPoints, ctx, splineType = SplineType.AkimaPeriodic)
        }
        if (path.isEmpty) return

        // 虚线样式
        val style = if (series.dashPattern.isNotEmpty()) {
            Stroke(width = strokeWidth, pathEffect = PathEffect.dashPathEffect(series.dashPattern.toFloatArray()))
        } else {
            Stroke(width = strokeWidth, cap = StrokeCap.Round)
        }
        drawPath(path, color = color, style = style)
    }

    /** 直线连线 */
    private fun buildStraightPath(points: List<Offset>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            path.lineTo(points[i].x, points[i].y)
        }
        return path
    }

    /**
     * 阶跃连线 — 移植自 LabPlot updateLines() 的 StartHorizontal/Vertical + Midpoint 分支。
     *
     * StartHorizontal：先水平 (p0 → (p1.x, p0.y))，再垂直 (→ p1)
     * StartVertical  ：先垂直 (p0 → (p0.x, p1.y))，再水平 (→ p1)
     * MidpointHorizontal：p0 → (中点x, p0.y) → (中点x, p1.y) → p1
     * MidpointVertical  ：p0 → (p0.x, 中点y) → (p1.x, 中点y) → p1
     */
    private fun buildStepPath(points: List<Offset>, startHorizontal: Boolean, midpoint: Boolean): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            val p0 = points[i - 1]
            val p1 = points[i]
            if (midpoint) {
                if (startHorizontal) {
                    val midX = (p0.x + p1.x) / 2f
                    path.lineTo(midX, p0.y)
                    path.lineTo(midX, p1.y)
                } else {
                    val midY = (p0.y + p1.y) / 2f
                    path.lineTo(p0.x, midY)
                    path.lineTo(p1.x, midY)
                }
            } else {
                if (startHorizontal) {
                    path.lineTo(p1.x, p0.y)
                } else {
                    path.lineTo(p0.x, p1.y)
                }
            }
            path.lineTo(p1.x, p1.y)
        }
        return path
    }

    /**
     * 分段连线 — 移植自 LabPlot Segments2/3。
     * 每 [segmentSize] 点连一段，连一段后跳过 [segmentSize]-1 点再连下一段。
     */
    private fun buildSegmentPath(points: List<Offset>, segmentSize: Int): Path {
        val path = Path()
        if (points.isEmpty()) return path
        var i = 0
        while (i + segmentSize - 1 < points.size) {
            path.moveTo(points[i].x, points[i].y)
            for (j in 1 until segmentSize) {
                path.lineTo(points[i + j].x, points[i + j].y)
            }
            i += segmentSize
        }
        return path
    }

    /** 样条类型 */
    private enum class SplineType { CubicNatural, CubicPeriodic, AkimaNatural, AkimaPeriodic }

    /**
     * 样条连线 — 调用 PlotSpline 做插值后转屏幕坐标。
     * 对应 LabPlot XYCurve::updateLines() 的 gsl_spline 调用。
     *
     * 注意：样条要求 x 严格单调递增。若数据未排序，先按 x 排序。
     */
    private fun buildSplinePath(
        logicalPoints: List<Pair<Double, Double>>,
        ctx: RenderContext,
        splineType: SplineType,
    ): Path {
        if (logicalPoints.size < 2) return Path()
        // 1. 按 x 排序（样条要求 x 单调递增）
        val sorted = logicalPoints.sortedBy { it.first }
        // 2. 去重 x（相邻 x 相同时样条会失败）
        val deduped = mutableListOf<Pair<Double, Double>>()
        for (p in sorted) {
            if (deduped.isEmpty() || abs(p.first - deduped.last().first) > 1e-12) {
                deduped.add(p)
            }
        }
        if (deduped.size < 2) return Path()

        val xs = DoubleArray(deduped.size) { deduped[it].first }
        val ys = DoubleArray(deduped.size) { deduped[it].second }
        // 3. 样条插值（每段 8 个采样点保证平滑）
        val samplesPerSegment = 8
        val interpolated = when (splineType) {
            SplineType.CubicNatural -> PlotSpline.cubicNatural(xs, ys, samplesPerSegment)
            SplineType.CubicPeriodic -> PlotSpline.cubicPeriodic(xs, ys, samplesPerSegment)
            SplineType.AkimaNatural -> {
                if (deduped.size >= 5) PlotSpline.akimaNatural(xs, ys, samplesPerSegment)
                else PlotSpline.cubicNatural(xs, ys, samplesPerSegment)  // 点数不足回退三次
            }
            SplineType.AkimaPeriodic -> {
                if (deduped.size >= 5) PlotSpline.akimaPeriodic(xs, ys, samplesPerSegment)
                else PlotSpline.cubicPeriodic(xs, ys, samplesPerSegment)
            }
        }
        // 4. 转屏幕坐标并构造路径
        val path = Path()
        if (interpolated.isEmpty()) return path
        // 裁剪到可见区
        val visible = interpolated.filter { (x, y) ->
            x in ctx.xMin..ctx.xMax && y in ctx.yMin..ctx.yMax
        }
        if (visible.isEmpty()) return path
        path.moveTo(
            ctx.xScale.map(visible[0].first).toFloat(),
            ctx.yScale.map(visible[0].second).toFloat()
        )
        for (i in 1 until visible.size) {
            path.lineTo(
                ctx.xScale.map(visible[i].first).toFloat(),
                ctx.yScale.map(visible[i].second).toFloat()
            )
        }
        return path
    }
}

/** Color 转 ARGB Int（android.graphics.Color.toInt 但避免直接依赖 android.graphics.Color） */
private fun Color.toArgb(): Int {
    val a = (alpha * 255).toInt() and 0xFF
    val r = (red * 255).toInt() and 0xFF
    val g = (green * 255).toInt() and 0xFF
    val b = (blue * 255).toInt() and 0xFF
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
