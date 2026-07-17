@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.feng.suixinji.ui.plot

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow

/**
 * 图表编辑面板 — Material 3 Expressive 底部弹窗。
 *
 * 5 个 tab（对齐 LabPlot CartesianPlot 属性面板）：
 * - 数据：CSV 粘贴 / 列预览
 * - 系列：列表 + 单系列编辑（类型/颜色/连线/标记/表达式）
 * - 轴：X/Y 标签 + 范围 + 尺度（Linear/Log10/Log2/Ln/Sqrt）
 * - 分析：拟合/平滑/FFT 等叠加（M2 占位，M3-M7 实现）
 * - 主题：Default/Tufte/Dark/Print
 *
 * 编辑期间持有可变 [PlotContent] 副本，确认时通过 [onConfirm] 回传。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlotEditorSheet(
    initialContent: PlotContent,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (PlotContent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var content by remember { mutableStateOf(initialContent) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("数据", "系列", "轴", "分析", "主题")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 顶栏：标题 + 取消/完成
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isEditing) "编辑图表" else "插入图表",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(4.dp))
                Button(onClick = { onConfirm(content) }) { Text(if (isEditing) "完成" else "插入") }
            }

            // 实时预览：任何页签的改动立即反映，所见即所得
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.foundation.Canvas(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp, max = 170.dp)
                        .padding(6.dp)
                ) {
                    val canvasRect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height)
                    val ctx = PlotEngine.buildContext(content, canvasRect)
                    with(PlotEngine) { render(content, ctx) }
                }
            }

            // Tab 切换（SegmentedButton）
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = tabIndex == i,
                        onClick = { tabIndex = i },
                        shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                    ) { Text(label) }
                }
            }

            // Tab 内容（可滚动）
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (tabIndex) {
                    0 -> DataTab(content) { content = it }
                    1 -> SeriesTab(content) { content = it }
                    2 -> AxesTab(content) { content = it }
                    3 -> AnalysisTab(content) { content = it }
                    4 -> ThemeTab(content) { content = it }
                }
            }
        }
    }
}

// ===========================================================================
// Tab: 数据 — CSV 粘贴 + 列预览
// ===========================================================================

@Composable
private fun DataTab(content: PlotContent, onChange: (PlotContent) -> Unit) {
    var csvText by remember { mutableStateOf("") }
    var parseError by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("CSV / TSV 粘贴导入", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = csvText,
            onValueChange = {
                csvText = it
                parseError = null
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 6,
            shape = RoundedCornerShape(16.dp),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            placeholder = { Text("x,y\n1,2\n2,4\n3,9") },
            supportingText = {
                parseError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    runCatching { parseCsv(csvText) }
                        .onSuccess { result ->
                            if (result.columns.isEmpty()) {
                                parseError = "未识别到数据列"
                            } else {
                                onChange(content.copy(columns = result.columns))
                                parseError = null
                            }
                        }
                        .onFailure { parseError = it.message ?: "解析失败" }
                },
                enabled = csvText.isNotBlank(),
            ) { Text("导入") }
            TextButton(onClick = {
                // 装载示例数据：y = x²
                val xs = (1..10).map { it.toDouble() }.toDoubleArray()
                val ys = xs.map { it * it }.toDoubleArray()
                onChange(content.copy(
                    columns = listOf(
                        PlotColumn("x", PlotColumnType.Numeric, xs),
                        PlotColumn("y", PlotColumnType.Numeric, ys),
                    )
                ))
            }) { Text("示例 y=x²") }
        }

        // 列编辑：改名 / 改值 / 删列 / 加列（"真实修改"的入口，不再只读预览）
        var editingColumn by remember { mutableStateOf(-1) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (content.columns.isEmpty()) "暂无数据列" else "数据列 (${content.columns.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                val name = uniqueColumnName(content, "col${content.columns.size + 1}")
                onChange(content.copy(columns = content.columns + PlotColumn(name, PlotColumnType.Numeric, DoubleArray(0))))
                editingColumn = content.columns.size
            }) { Text("添加列") }
        }
        content.columns.forEachIndexed { index, col ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            col.name,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${col.type.tag} · ${col.rowCount} 行",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { editingColumn = if (editingColumn == index) -1 else index }) {
                            Text(if (editingColumn == index) "收起" else "编辑")
                        }
                    }
                    if (editingColumn == index) {
                        ColumnEditor(
                            column = col,
                            onApply = { newName, newValues ->
                                val safeName = if (newName == col.name) col.name
                                    else uniqueColumnName(content, newName.ifBlank { col.name })
                                val updatedColumns = content.columns.toMutableList().apply {
                                    this[index] = col.copy(name = safeName, values = newValues)
                                }
                                // 改名后同步所有系列的列引用，避免图表悄悄断连
                                val updatedSeries = content.series.map { s ->
                                    s.copy(
                                        xColumnName = if (s.xColumnName == col.name) safeName else s.xColumnName,
                                        yColumnName = if (s.yColumnName == col.name) safeName else s.yColumnName,
                                        errorColumnName = if (s.errorColumnName == col.name) safeName else s.errorColumnName,
                                    )
                                }
                                onChange(content.copy(columns = updatedColumns, series = updatedSeries))
                                editingColumn = -1
                            },
                            onDelete = {
                                onChange(content.copy(columns = content.columns.filterIndexed { i, _ -> i != index }))
                                editingColumn = -1
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 生成不与现有列冲突的列名。 */
private fun uniqueColumnName(content: PlotContent, base: String): String {
    if (content.columns.none { it.name == base }) return base
    var i = 2
    while (content.columns.any { it.name == "$base$i" }) i++
    return "$base$i"
}

/** 单列就地编辑器：列名 + 每行一个值的文本区。 */
@Composable
private fun ColumnEditor(
    column: PlotColumn,
    onApply: (String, DoubleArray) -> Unit,
    onDelete: () -> Unit,
) {
    var nameText by remember(column.name) { mutableStateOf(column.name) }
    var valuesText by remember(column) {
        mutableStateOf(
            column.numericValues().take(2000)
                .joinToString("\n") { if (it.isFinite()) trimNumber(it) else "" }
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = nameText,
            onValueChange = { nameText = it },
            label = { Text("列名") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = valuesText,
            onValueChange = { valuesText = it },
            label = { Text("数值（每行一个，可粘贴）") },
            minLines = 4,
            maxLines = 10,
            shape = RoundedCornerShape(12.dp),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val values = valuesText
                    .split('\n', ',', ';', '\t')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { it.toDoubleOrNull() ?: Double.NaN }
                    .take(MAX_PLOT_ROWS)
                    .toDoubleArray()
                onApply(nameText.trim(), values)
            }) { Text("应用") }
            TextButton(onClick = onDelete) {
                Text("删除列", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** 数值显示：整数去掉小数点，其余保留输入精度的紧凑形式。 */
private fun trimNumber(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

// ===========================================================================
// Tab: 系列 — 列表 + 单系列编辑
// ===========================================================================

@Composable
private fun SeriesTab(content: PlotContent, onChange: (PlotContent) -> Unit) {
    var editingIndex by remember { mutableStateOf(-1) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("系列 (${content.series.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            FilledIconButton(
                onClick = {
                    val newName = "系列 ${content.series.size + 1}"
                    val xCol = content.columns.firstOrNull()?.name ?: ""
                    val yCol = content.columns.getOrNull(1)?.name ?: xCol
                    val newSeries = PlotSeries(
                        name = newName,
                        xColumnName = xCol,
                        yColumnName = yCol,
                    )
                    onChange(content.copy(series = content.series + newSeries))
                },
                modifier = Modifier.size(40.dp),
            ) { Icon(Icons.Default.Add, contentDescription = "添加系列") }
        }

        if (content.series.isEmpty()) {
            EmptyHint("点击 + 添加系列")
            return@Column
        }

        content.series.forEachIndexed { i, s ->
            SeriesCard(
                series = s,
                expanded = i == editingIndex,
                content = content,
                onClick = { editingIndex = if (editingIndex == i) -1 else i },
                onChange = { newSeries ->
                    onChange(content.copy(series = content.series.mapIndexed { j, old -> if (j == i) newSeries else old }))
                },
                onDelete = {
                    onChange(content.copy(series = content.series.filterIndexed { j, _ -> j != i }))
                    if (editingIndex == i) editingIndex = -1
                },
            )
        }
    }
}

@Composable
private fun SeriesCard(
    series: PlotSeries,
    expanded: Boolean,
    content: PlotContent,
    onClick: () -> Unit,
    onChange: (PlotSeries) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        onClick = onClick,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 颜色色块
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(series.color))
                )
                Spacer(Modifier.width(8.dp))
                Text(series.name.ifBlank { "未命名" }, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(series.type.tag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "删除") }
            }

            if (expanded) {
                // 系列名称
                OutlinedTextField(
                    value = series.name,
                    onValueChange = { onChange(series.copy(name = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("系列名称") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                // X/Y 列选择
                ColumnPicker(
                    label = "X 列",
                    selected = series.xColumnName,
                    columns = content.columns,
                    onSelected = { onChange(series.copy(xColumnName = it)) },
                )
                ColumnPicker(
                    label = "Y 列",
                    selected = series.yColumnName,
                    columns = content.columns,
                    onSelected = { onChange(series.copy(yColumnName = it)) },
                )
                // 类型 chip
                Text("系列类型", style = MaterialTheme.typography.labelMedium)
                SeriesTypeChips(series.type) { onChange(series.copy(type = it)) }
                // 颜色
                ColorRow(series.color) { onChange(series.copy(color = it)) }
                // 连线类型
                Text("连线", style = MaterialTheme.typography.labelMedium)
                LineTypeChips(series.lineType) { onChange(series.copy(lineType = it)) }
                // 线宽
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("线宽", modifier = Modifier.width(56.dp))
                    Slider(
                        value = series.lineWidth,
                        onValueChange = { onChange(series.copy(lineWidth = it)) },
                        valueRange = 0.5f..6f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${series.lineWidth.toFixed(1)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(36.dp))
                }
                // 标记
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("显示标记", modifier = Modifier.width(80.dp))
                    Switch(
                        checked = series.showMarker,
                        onCheckedChange = { onChange(series.copy(showMarker = it)) },
                    )
                }
                if (series.showMarker) {
                    Text("标记形状", style = MaterialTheme.typography.labelMedium)
                    MarkerChips(series.marker) { onChange(series.copy(marker = it)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("标记大小", modifier = Modifier.width(72.dp))
                        Slider(
                            value = series.markerSize,
                            onValueChange = { onChange(series.copy(markerSize = it)) },
                            valueRange = 2f..16f,
                            modifier = Modifier.weight(1f),
                        )
                        Text("${series.markerSize.toFixed(0)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(36.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("填充", modifier = Modifier.width(80.dp))
                        Switch(
                            checked = series.fillMarker,
                            onCheckedChange = { onChange(series.copy(fillMarker = it)) },
                        )
                    }
                }
                // 函数系列表达式
                if (series.type == PlotSeriesType.Formula) {
                    OutlinedTextField(
                        value = series.expression,
                        onValueChange = { onChange(series.copy(expression = it)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("表达式 f(x)") },
                        placeholder = { Text("sin(x) + cos(2*x)") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                        supportingText = {
                            if (series.expression.isNotBlank() && !PlotExpression.isValid(series.expression)) {
                                Text("表达式语法错误", color = MaterialTheme.colorScheme.error)
                            } else {
                                Text("支持 sin/cos/exp/log/sqrt/pow 等")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnPicker(label: String, selected: String, columns: List<PlotColumn>, onSelected: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        if (columns.isEmpty()) {
            Text("（请先在「数据」tab 导入列）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.heightIn(max = 120.dp)) {
            items(columns) { col ->
                FilterChip(
                    selected = selected == col.name,
                    onClick = { onSelected(col.name) },
                    label = { Text(col.name) },
                    leadingIcon = if (selected == col.name) ({ Icon(Icons.Default.Add, null) }) else null,
                )
            }
        }
    }
}

@Composable
private fun SeriesTypeChips(selected: PlotSeriesType, onSelected: (PlotSeriesType) -> Unit) {
    val types = listOf(
        PlotSeriesType.Line to "线",
        PlotSeriesType.LineSymbol to "线+点",
        PlotSeriesType.Scatter to "散点",
        PlotSeriesType.LineSpline to "样条",
        PlotSeriesType.LineHorizontalStep to "阶梯",
        PlotSeriesType.Formula to "公式",
        PlotSeriesType.Histogram to "直方图",
        PlotSeriesType.BarPlot to "柱状图",
    )
    ChipFlowRow(types, selected) { onSelected(it) }
}

@Composable
private fun LineTypeChips(selected: PlotLineType, onSelected: (PlotLineType) -> Unit) {
    val types = listOf(
        PlotLineType.Line to "直线",
        PlotLineType.NoLine to "无",
        PlotLineType.StartHorizontal to "水平阶梯",
        PlotLineType.StartVertical to "垂直阶梯",
        PlotLineType.Segments2 to "2段",
        PlotLineType.SplineCubicNatural to "三次样条",
        PlotLineType.SplineAkimaNatural to "Akima",
    )
    ChipFlowRow(types, selected) { onSelected(it) }
}

@Composable
private fun MarkerChips(selected: PlotMarker, onSelected: (PlotMarker) -> Unit) {
    val types = listOf(
        PlotMarker.Circle to "○",
        PlotMarker.Square to "□",
        PlotMarker.EquilateralTriangle to "△",
        PlotMarker.Diamond to "◇",
        PlotMarker.Plus to "+",
        PlotMarker.Cross to "✕",
        PlotMarker.Star5 to "★",
        PlotMarker.Asterisk to "✱",
        PlotMarker.Pentagon to "⬠",
        PlotMarker.Hexagon to "⬡",
    )
    ChipFlowRow(types, selected) { onSelected(it) }
}

@Composable
private fun <T> ChipFlowRow(items: List<Pair<T, String>>, selected: T, onSelected: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelected(value) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun ColorRow(color: Long, onSelected: (Long) -> Unit) {
    val palette = listOf(
        0xFF1A73E8L, 0xFFEA4335L, 0xFF34A853L, 0xFFFBBC04L,
        0xFF9C27B0L, 0xFF009688L, 0xFFFF5722L, 0xFF607D8BL,
        0xFFE91E63L, 0xFF3F51B5L, 0xFF8BC34AL, 0xFF795548L,
    )
    Text("颜色", style = MaterialTheme.typography.labelMedium)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        palette.forEach { c ->
            val isSel = c == color
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .then(
                        if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    .clickable { onSelected(c) }
            )
        }
    }
}

// ===========================================================================
// Tab: 轴 — X/Y 标签 + 范围 + 尺度
// ===========================================================================

@Composable
private fun AxesTab(content: PlotContent, onChange: (PlotContent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AxisEditor("X 轴", content.xAxis) { onChange(content.copy(xAxis = it)) }
        AxisEditor("Y 轴", content.yAxis) { onChange(content.copy(yAxis = it)) }
    }
}

@Composable
private fun AxisEditor(label: String, axis: PlotAxis, onChange: (PlotAxis) -> Unit) {
    var minText by remember(axis.min) { mutableStateOf(axis.min?.toString() ?: "") }
    var maxText by remember(axis.max) { mutableStateOf(axis.max?.toString() ?: "") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = axis.label,
                onValueChange = { onChange(axis.copy(label = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("轴标题") },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minText,
                    onValueChange = {
                        minText = it
                        val d = it.trim().toDoubleOrNull()
                        onChange(axis.copy(min = d))
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("最小值") },
                    placeholder = { Text("自动") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = {
                        maxText = it
                        val d = it.trim().toDoubleOrNull()
                        onChange(axis.copy(max = d))
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("最大值") },
                    placeholder = { Text("自动") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                )
            }
            Text("尺度", style = MaterialTheme.typography.labelMedium)
            val scales = listOf(
                PlotAxisScale.Linear to "线性",
                PlotAxisScale.Log10 to "log10",
                PlotAxisScale.Log2 to "log2",
                PlotAxisScale.Ln to "ln",
                PlotAxisScale.Sqrt to "√",
            )
            ChipFlowRow(scales, axis.scale) { onChange(axis.copy(scale = it)) }
        }
    }
}

// ===========================================================================
// Tab: 分析 — M3 回归分析 / 平滑 / 微积分 / 插值
// ===========================================================================

/** 分析类型选项 */
private enum class AnalysisType(val label: String) {
    PolynomialFit("多项式拟合"),
    NonlinearFit("非线性拟合"),
    Smoothing("平滑"),
    Calculus("微积分"),
    Interpolation("插值"),
    SignalProcessing("信号处理"),
    FFTFilter("FFT 滤波"),
    BaselineCorrection("基线校正"),
    DataReduction("数据约简"),
    Statistics("统计分析"),
}

@Composable
private fun AnalysisTab(content: PlotContent, onChange: (PlotContent) -> Unit) {
    var showTypePicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("分析叠加", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            FilledIconButton(
                onClick = { showTypePicker = !showTypePicker },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(if (showTypePicker) Icons.Filled.Add else Icons.Filled.Add, contentDescription = "添加分析")
            }
        }

        if (content.series.isEmpty()) {
            Text(
                "请先在「系列」tab 添加数据系列，再添加分析。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        if (showTypePicker) {
            AnalysisTypePicker(content = content, onPick = { type ->
                val analysis = createAnalysis(type, content.series.first().name)
                onChange(content.copy(analyses = content.analyses + analysis))
                showTypePicker = false
            })
        }

        if (content.analyses.isEmpty()) {
            Text(
                "点击右上角 + 添加分析叠加。支持多项式/非线性拟合、平滑、微积分、插值。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            content.analyses.forEachIndexed { index, analysis ->
                AnalysisCard(
                    analysis = analysis,
                    content = content,
                    onChange = { newAnalysis ->
                        val newList = content.analyses.toMutableList()
                        newList[index] = newAnalysis
                        onChange(content.copy(analyses = newList))
                    },
                    onDelete = {
                        val newList = content.analyses.toMutableList()
                        newList.removeAt(index)
                        onChange(content.copy(analyses = newList))
                    },
                )
            }
        }
    }
}

@Composable
private fun AnalysisTypePicker(content: PlotContent, onPick: (AnalysisType) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("选择分析类型", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnalysisType.entries.forEach { type ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    onClick = { onPick(type) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(type.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun createAnalysis(type: AnalysisType, seriesName: String): PlotAnalysis {
    val id = System.currentTimeMillis().toString()
    return when (type) {
        AnalysisType.PolynomialFit -> PlotAnalysis.PolynomialFit(id, seriesName, degree = 2)
        AnalysisType.NonlinearFit -> PlotAnalysis.NonlinearFit(id, seriesName, category = FitModelCategory.Peak, modelTag = "gaussian")
        AnalysisType.Smoothing -> PlotAnalysis.Smoothing(id, seriesName, method = "moving_average", windowSize = 5)
        AnalysisType.Calculus -> PlotAnalysis.Calculus(id, seriesName, operation = "derivative", order = 1)
        AnalysisType.Interpolation -> PlotAnalysis.Interpolation(id, seriesName, method = "cspline", resolution = 100)
        AnalysisType.SignalProcessing -> PlotAnalysis.SignalProcessing(id, seriesName, operation = "fft")
        AnalysisType.FFTFilter -> PlotAnalysis.FFTFilter(id, seriesName, cutoff = 0.2)
        AnalysisType.BaselineCorrection -> PlotAnalysis.BaselineCorrection(id, seriesName)
        AnalysisType.DataReduction -> PlotAnalysis.DataReduction(id, seriesName, tolerance = 0.05)
        AnalysisType.Statistics -> PlotAnalysis.Statistics(id, seriesName, operation = "histogram")
    }
}

@Composable
private fun AnalysisCard(
    analysis: PlotAnalysis,
    content: PlotContent,
    onChange: (PlotAnalysis) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 头部：类型 + 删除
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    analysisLabel(analysis),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除", tint = MaterialTheme.colorScheme.error)
                }
            }

            // 目标系列选择
            Text("目标系列", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SeriesChipRow(
                series = content.series,
                selected = analysis.targetSeriesName,
                onSelect = { name -> onChange(updateTarget(analysis, name)) },
            )

            // 类型特定参数
            when (analysis) {
                is PlotAnalysis.PolynomialFit -> PolynomialFitParams(analysis, onChange)
                is PlotAnalysis.NonlinearFit -> NonlinearFitParams(analysis, onChange)
                is PlotAnalysis.Smoothing -> SmoothingParams(analysis, onChange)
                is PlotAnalysis.Calculus -> CalculusParams(analysis, onChange)
                is PlotAnalysis.Interpolation -> InterpolationParams(analysis, onChange)
                is PlotAnalysis.SignalProcessing -> SignalProcessingParams(analysis, onChange)
                is PlotAnalysis.FFTFilter -> FFTFilterParams(analysis, onChange)
                is PlotAnalysis.BaselineCorrection -> BaselineCorrectionParams(analysis, onChange)
                is PlotAnalysis.DataReduction -> DataReductionParams(analysis, onChange)
                is PlotAnalysis.Statistics -> StatisticsParams(analysis, onChange)
            }

            // 拟合结果（实时计算）
            val output = remember(analysis, content) { runCatching { PlotAnalysisEngine.compute(analysis, content) }.getOrNull() }
            output?.fitResult?.let { FitResultView(it) }
        }
    }
}

private fun analysisLabel(a: PlotAnalysis): String = when (a) {
    is PlotAnalysis.PolynomialFit -> "多项式 ${a.degree} 次拟合"
    is PlotAnalysis.NonlinearFit -> "非线性拟合 (${a.category.tag}:${a.modelTag})"
    is PlotAnalysis.Smoothing -> "平滑 (${a.method})"
    is PlotAnalysis.Calculus -> if (a.operation == "derivative") "${a.order} 阶导数" else "积分"
    is PlotAnalysis.Interpolation -> "插值 (${a.method})"
    is PlotAnalysis.SignalProcessing -> "信号处理 (${a.operation})"
    is PlotAnalysis.FFTFilter -> "FFT 滤波 (${a.filterType.tag})"
    is PlotAnalysis.BaselineCorrection -> "基线校正 (${a.method})"
    is PlotAnalysis.DataReduction -> "数据约简 (${a.method})"
    is PlotAnalysis.Statistics -> "统计 (${a.operation})"
}

private fun updateTarget(analysis: PlotAnalysis, name: String): PlotAnalysis = when (analysis) {
    is PlotAnalysis.PolynomialFit -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.NonlinearFit -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.Smoothing -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.Calculus -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.Interpolation -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.SignalProcessing -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.FFTFilter -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.BaselineCorrection -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.DataReduction -> analysis.copy(targetSeriesName = name)
    is PlotAnalysis.Statistics -> analysis.copy(targetSeriesName = name)
}

@Composable
private fun SeriesChipRow(series: List<PlotSeries>, selected: String, onSelect: (String) -> Unit) {
    if (series.isEmpty()) {
        Text("（无系列）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        series.forEach { s ->
            FilterChip(
                selected = s.name == selected,
                onClick = { onSelect(s.name) },
                label = { Text(s.name, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}

// ---- 多项式拟合参数 ----
@Composable
private fun PolynomialFitParams(a: PlotAnalysis.PolynomialFit, onChange: (PlotAnalysis.PolynomialFit) -> Unit) {
    Text("阶数: ${a.degree}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = a.degree.toFloat(),
        onValueChange = { onChange(a.copy(degree = it.toInt().coerceIn(1, 9))) },
        valueRange = 1f..9f,
        steps = 7,
    )
}

// ---- 非线性拟合参数 ----
@Composable
private fun NonlinearFitParams(a: PlotAnalysis.NonlinearFit, onChange: (PlotAnalysis.NonlinearFit) -> Unit) {
    Text("模型类别", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FitModelCategory.entries.forEach { cat ->
            FilterChip(
                selected = a.category == cat,
                onClick = {
                    // 切换类别时，默认模型 tag 设为该类别的第一个
                    val defaultTag = when (cat) {
                        FitModelCategory.Basic -> "poly_2"
                        FitModelCategory.Peak -> "gaussian"
                        FitModelCategory.Growth -> "sigmoid"
                        FitModelCategory.Distribution -> "gaussian"
                        FitModelCategory.Custom -> "poly_1"
                    }
                    onChange(a.copy(category = cat, modelTag = defaultTag))
                },
                label = { Text(cat.tag, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Text("模型 tag", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = a.modelTag,
        onValueChange = { onChange(a.copy(modelTag = it.trim())) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        placeholder = { Text("如 gaussian / sigmoid / poly_2") },
    )
    Text("初始参数（逗号分隔，留空自动估计）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = a.initialParams,
        onValueChange = { onChange(a.copy(initialParams = it)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        placeholder = { Text("如 1.0, 0.5, 2.0") },
    )
    Text("权重类型", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FitWeightType.entries.forEach { w ->
            FilterChip(
                selected = a.weightType == w,
                onClick = { onChange(a.copy(weightType = w)) },
                label = { Text(w.tag, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Text("最大迭代: ${a.maxIterations}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = a.maxIterations.toFloat(),
        onValueChange = { onChange(a.copy(maxIterations = it.toInt().coerceIn(50, 2000))) },
        valueRange = 50f..2000f,
    )
    Text("收敛阈值: ${"%.1e".format(a.eps)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = (kotlin.math.log10(a.eps).toFloat() + 10f) / 8f,  // 1e-10..1e-2 → 0..1
        onValueChange = { v ->
            val eps = 10.0.pow((v * 8f - 10f).toDouble())
            onChange(a.copy(eps = eps))
        },
    )
}

// ---- 平滑参数 ----
@Composable
private fun SmoothingParams(a: PlotAnalysis.Smoothing, onChange: (PlotAnalysis.Smoothing) -> Unit) {
    Text("方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("moving_average" to "移动平均", "savitzky_golay" to "S-G", "percentile" to "百分位", "lowess" to "LOWESS").forEach { (tag, label) ->
            FilterChip(
                selected = a.method == tag,
                onClick = { onChange(a.copy(method = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Text("窗口大小: ${a.windowSize}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = a.windowSize.toFloat(),
        onValueChange = { onChange(a.copy(windowSize = it.toInt().coerceIn(2, 51))) },
        valueRange = 2f..51f,
    )
    if (a.method == "moving_average" || a.method == "lowess") {
        Text("权重", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("uniform", "triangular", "binomial", "parabolic", "quartic", "triweight", "tricube", "cosine").forEach { w ->
                FilterChip(
                    selected = a.weightType == w,
                    onClick = { onChange(a.copy(weightType = w)) },
                    label = { Text(w, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Text("边界填充", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("none", "nearest", "mirror", "constant", "periodic").forEach { p ->
                FilterChip(
                    selected = a.padMode == p,
                    onClick = { onChange(a.copy(padMode = p)) },
                    label = { Text(p, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
    if (a.method == "savitzky_golay") {
        Text("多项式阶数: ${a.sgOrder}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.sgOrder.toFloat(),
            onValueChange = { onChange(a.copy(sgOrder = it.toInt().coerceIn(1, 5))) },
            valueRange = 1f..5f,
        )
    }
    if (a.method == "percentile") {
        Text("百分位: ${"%.2f".format(a.percentile)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.percentile.toFloat(),
            onValueChange = { onChange(a.copy(percentile = it.toDouble().coerceIn(0.0, 1.0))) },
            valueRange = 0f..1f,
        )
    }
}

// ---- 微积分参数 ----
@Composable
private fun CalculusParams(a: PlotAnalysis.Calculus, onChange: (PlotAnalysis.Calculus) -> Unit) {
    Text("操作", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("derivative" to "求导", "integral" to "积分").forEach { (tag, label) ->
            FilterChip(
                selected = a.operation == tag,
                onClick = { onChange(a.copy(operation = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    if (a.operation == "derivative") {
        Text("阶数: ${a.order}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.order.toFloat(),
            onValueChange = { onChange(a.copy(order = it.toInt().coerceIn(1, 6))) },
            valueRange = 1f..6f,
        )
        Text("精度阶: ${a.derivAccuracy}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2 to "2 阶", 4 to "4 阶").forEach { (acc, label) ->
                FilterChip(
                    selected = a.derivAccuracy == acc,
                    onClick = { onChange(a.copy(derivAccuracy = acc)) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    } else {
        Text("积分方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "矩形", 1 to "梯形", 2 to "Simpson", 3 to "Simpson 3/8").forEach { (m, label) ->
                FilterChip(
                    selected = a.order == m,
                    onClick = { onChange(a.copy(order = m)) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
}

// ---- 插值参数 ----
@Composable
private fun InterpolationParams(a: PlotAnalysis.Interpolation, onChange: (PlotAnalysis.Interpolation) -> Unit) {
    Text("方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("linear" to "线性", "cspline" to "三次样条", "akima" to "Akima", "pchip" to "PCHIP", "steffen" to "Steffen").forEach { (tag, label) ->
            FilterChip(
                selected = a.method == tag,
                onClick = { onChange(a.copy(method = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Text("分辨率: ${a.resolution}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = a.resolution.toFloat(),
        onValueChange = { onChange(a.copy(resolution = it.toInt().coerceIn(10, 1000))) },
        valueRange = 10f..1000f,
    )
}

// ---- 信号处理参数 ----
@Composable
private fun SignalProcessingParams(a: PlotAnalysis.SignalProcessing, onChange: (PlotAnalysis.SignalProcessing) -> Unit) {
    Text("操作", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("fft" to "FFT", "hilbert" to "Hilbert", "autocorrelation" to "自相关", "crosscorrelation" to "互相关", "convolution" to "卷积").forEach { (tag, label) ->
            FilterChip(
                selected = a.operation == tag,
                onClick = { onChange(a.copy(operation = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    if (a.operation == "fft") {
        Text("窗函数", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WindowType.entries.forEach { w ->
                FilterChip(
                    selected = a.window == w,
                    onClick = { onChange(a.copy(window = w)) },
                    label = { Text(w.tag, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Text("结果类型", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DftResultType.entries.forEach { r ->
                FilterChip(
                    selected = a.resultType == r,
                    onClick = { onChange(a.copy(resultType = r)) },
                    label = { Text(r.tag, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        FilterChip(
            selected = a.twoSided,
            onClick = { onChange(a.copy(twoSided = !a.twoSided)) },
            label = { Text("双侧频谱", style = MaterialTheme.typography.labelSmall) },
        )
    }
}

// ---- FFT 滤波参数 ----
@Composable
private fun FFTFilterParams(a: PlotAnalysis.FFTFilter, onChange: (PlotAnalysis.FFTFilter) -> Unit) {
    Text("滤波器类型", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterType.entries.forEach { t ->
            FilterChip(
                selected = a.filterType == t,
                onClick = { onChange(a.copy(filterType = t)) },
                label = { Text(t.tag, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Text("滤波器形式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterForm.entries.forEach { f ->
            FilterChip(
                selected = a.filterForm == f,
                onClick = { onChange(a.copy(filterForm = f)) },
                label = { Text(f.tag, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    if (a.filterForm == FilterForm.Butterworth) {
        Text("阶数: ${a.order}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.order.toFloat(),
            onValueChange = { onChange(a.copy(order = it.toInt().coerceIn(1, 12))) },
            valueRange = 1f..12f,
        )
    }
    Text("截止频率: ${"%.3f".format(a.cutoff)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = a.cutoff.toFloat(),
        onValueChange = { onChange(a.copy(cutoff = it.toDouble().coerceAtLeast(0.0))) },
        valueRange = 0f..1f,
    )
    if (a.filterType == FilterType.BandPass || a.filterType == FilterType.BandReject) {
        Text("带宽: ${"%.3f".format(a.bandwidth)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.bandwidth.toFloat(),
            onValueChange = { onChange(a.copy(bandwidth = it.toDouble().coerceAtLeast(0.0))) },
            valueRange = 0f..1f,
        )
    }
}

// ---- 基线校正参数 ----
@Composable
private fun BaselineCorrectionParams(a: PlotAnalysis.BaselineCorrection, onChange: (PlotAnalysis.BaselineCorrection) -> Unit) {
    Text("方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("arpls" to "arPLS", "minimum" to "最小值", "maximum" to "最大值", "mean" to "均值", "median" to "中位数", "endpoints" to "端点", "linreg" to "线性回归").forEach { (tag, label) ->
            FilterChip(
                selected = a.method == tag,
                onClick = { onChange(a.copy(method = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    if (a.method == "arpls") {
        Text("平滑度 (λ=10^${a.arplsSmoothness})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.arplsSmoothness.toFloat(),
            onValueChange = { onChange(a.copy(arplsSmoothness = it.toInt().coerceIn(1, 12))) },
            valueRange = 1f..12f,
        )
        Text("终止比: ${"%.3f".format(a.arplsTerminationRatio)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.arplsTerminationRatio.toFloat(),
            onValueChange = { onChange(a.copy(arplsTerminationRatio = it.toDouble().coerceIn(0.001, 0.5))) },
            valueRange = 0.001f..0.5f,
        )
        Text("最大迭代: ${a.arplsIterations}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.arplsIterations.toFloat(),
            onValueChange = { onChange(a.copy(arplsIterations = it.toInt().coerceIn(5, 100))) },
            valueRange = 5f..100f,
        )
    }
}

// ---- 数据约简参数 ----
@Composable
private fun DataReductionParams(a: PlotAnalysis.DataReduction, onChange: (PlotAnalysis.DataReduction) -> Unit) {
    Text("方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("douglas_peucker" to "DP", "visvalingam_whyatt" to "VW", "nthpoint" to "Nth", "reumann_witkam" to "RW").forEach { (tag, label) ->
            FilterChip(
                selected = a.method == tag,
                onClick = { onChange(a.copy(method = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    if (a.method in listOf("douglas_peucker", "reumann_witkam")) {
        Text("容差: ${"%.4f".format(a.tolerance)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.tolerance.toFloat(),
            onValueChange = { onChange(a.copy(tolerance = it.toDouble().coerceAtLeast(0.0))) },
            valueRange = 0f..1f,
        )
    }
    if (a.method == "visvalingam_whyatt" || a.method == "nthpoint" || a.targetPointCount > 0) {
        Text("目标点数: ${a.targetPointCount} (0=自动)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = a.targetPointCount.toFloat(),
            onValueChange = { onChange(a.copy(targetPointCount = it.toInt().coerceIn(0, 500))) },
            valueRange = 0f..500f,
        )
    }
}

// ---- 统计分析参数 ----
@Composable
private fun StatisticsParams(a: PlotAnalysis.Statistics, onChange: (PlotAnalysis.Statistics) -> Unit) {
    Text("操作", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("histogram" to "直方图", "kde" to "KDE", "qq" to "QQ 图", "box" to "箱线图", "describe" to "描述统计").forEach { (tag, label) ->
            FilterChip(
                selected = a.operation == tag,
                onClick = { onChange(a.copy(operation = tag)) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    when (a.operation) {
        "histogram" -> {
            Text("分箱方法", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HistogramBinning.entries.forEach { b ->
                    FilterChip(
                        selected = a.binning == b,
                        onClick = { onChange(a.copy(binning = b)) },
                        label = { Text(b.tag, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            if (a.binning == HistogramBinning.ByNumber) {
                Text("箱数: ${a.binCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = a.binCount.toFloat(),
                    onValueChange = { onChange(a.copy(binCount = it.toInt().coerceIn(1, 100))) },
                    valueRange = 1f..100f,
                )
            }
            if (a.binning == HistogramBinning.ByWidth) {
                Text("箱宽: ${"%.3f".format(a.binWidth)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(
                    value = a.binWidth.toFloat(),
                    onValueChange = { onChange(a.copy(binWidth = it.toDouble().coerceAtLeast(0.001))) },
                    valueRange = 0.001f..10f,
                )
            }
            Text("归一化", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HistogramNormalization.entries.forEach { n ->
                    FilterChip(
                        selected = a.normalization == n,
                        onClick = { onChange(a.copy(normalization = n)) },
                        label = { Text(n.tag, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
        "kde" -> {
            Text("带宽 (0=Silverman 自动): ${"%.3f".format(a.kdeBandwidth)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = a.kdeBandwidth.toFloat(),
                onValueChange = { onChange(a.copy(kdeBandwidth = it.toDouble().coerceAtLeast(0.0))) },
                valueRange = 0f..2f,
            )
            Text("网格点数: ${a.kdeGridPoints}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = a.kdeGridPoints.toFloat(),
                onValueChange = { onChange(a.copy(kdeGridPoints = it.toInt().coerceIn(20, 500))) },
                valueRange = 20f..500f,
            )
        }
        "qq" -> {
            Text("理论分布", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("normal" to "正态", "exponential" to "指数", "uniform" to "均匀").forEach { (tag, label) ->
                    FilterChip(
                        selected = a.qqDistribution == tag,
                        onClick = { onChange(a.copy(qqDistribution = tag)) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
    }
}

// ---- 拟合结果展示 ----
@Composable
private fun FitResultView(result: FitResult) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("拟合结果", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(
                    if (result.converged) "✓ 收敛 (${result.iterations} 次)" else "✗ ${result.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (result.converged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            // 系数表
            result.paramNames.forEachIndexed { i, name ->
                val v = result.params.getOrNull(i) ?: 0.0
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("%.6g".format(v), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
            HorizontalDividerColor()
            // 统计量
            StatRow("R²", "%.6f".format(result.rSquared))
            StatRow("调整 R²", "%.6f".format(result.adjustedRSquared))
            StatRow("RMSE", "%.6g".format(result.rmse))
            StatRow("MAE", "%.6g".format(result.mae))
            StatRow("AIC", "%.4f".format(result.aic))
            StatRow("BIC", "%.4f".format(result.bic))
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun HorizontalDividerColor() {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

// ===========================================================================
// Tab: 主题
// ===========================================================================

@Composable
private fun ThemeTab(content: PlotContent, onChange: (PlotContent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("主题", style = MaterialTheme.typography.titleMedium)
        val themes = listOf(
            PlotThemeName.Default to "默认",
            PlotThemeName.Tufte to "Tufte",
            PlotThemeName.Dark to "深色",
            PlotThemeName.Print to "打印",
        )
        themes.forEach { (theme, label) ->
            val selected = content.theme == theme
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { onChange(content.copy(theme = theme)) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    if (selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ===========================================================================
// 工具
// ===========================================================================

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun Float.toFixed(digits: Int): String = "%.${digits}f".format(this)
