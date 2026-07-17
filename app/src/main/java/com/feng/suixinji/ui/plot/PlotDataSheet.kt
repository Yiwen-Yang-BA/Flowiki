package com.feng.suixinji.ui.plot

import kotlin.math.*

/**
 * 列式数据容器 — 对应 LabPlot Spreadsheet。
 *
 * 提供：行列操作（增删/排序/筛选/归一化）、列统计+sparkline、序列生成器。
 * 纯函数 + JVM 单测友好，不依赖 Android/Compose。
 */

// ---------------------------------------------------------------------------
// 列统计
// ---------------------------------------------------------------------------

data class ColumnStats(
    val count: Int,
    val missing: Int,
    val min: Double,
    val max: Double,
    val mean: Double,
    val variance: Double,
    val std: Double,
    val median: Double,
    val q1: Double,
    val q3: Double,
    val iqr: Double,
    val skewness: Double,
    val kurtosis: Double,
    val sum: Double,
) {
    companion object {
        val EMPTY = ColumnStats(0, 0, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
            Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
    }
}

/** 计算数值列的统计量。忽略 NaN。 */
fun computeColumnStats(values: DoubleArray): ColumnStats {
    val valid = values.filter { !it.isNaN() }
    if (valid.isEmpty()) return ColumnStats.EMPTY
    val n = valid.size
    val missing = values.size - n
    val sorted = valid.sorted()
    val sum = sorted.sum()
    val mean = sum / n
    val variance = sorted.fold(0.0) { acc, v -> acc + (v - mean).pow(2) } / n
    val std = sqrt(variance)

    fun quantile(p: Double): Double {
        if (n == 1) return sorted[0]
        val idx = p * (n - 1)
        val lo = floor(idx).toInt()
        val hi = ceil(idx).toInt().coerceAtMost(n - 1)
        if (lo == hi) return sorted[lo]
        val frac = idx - lo
        return sorted[lo] * (1 - frac) + sorted[hi] * frac
    }
    val median = quantile(0.5)
    val q1 = quantile(0.25)
    val q3 = quantile(0.75)
    val iqr = q3 - q1

    // 偏度 / 峰度（excess kurtosis）
    val skew = if (std > 0) valid.fold(0.0) { acc, v -> acc + ((v - mean) / std).pow(3) } / n else 0.0
    val kurt = if (std > 0) valid.fold(0.0) { acc, v -> acc + ((v - mean) / std).pow(4) } / n - 3.0 else 0.0

    return ColumnStats(
        count = n, missing = missing,
        min = sorted.first(), max = sorted.last(),
        mean = mean, variance = variance, std = std,
        median = median, q1 = q1, q3 = q3, iqr = iqr,
        skewness = skew, kurtosis = kurt, sum = sum,
    )
}

// ---------------------------------------------------------------------------
// Sparkline — 返回归一化到 0..1 的点序列，供 UI 预览绘制
// ---------------------------------------------------------------------------

/** 返回 sparkline 数据点（归一化 0..1 的 x,y 对），最多 [maxPoints] 个。 */
fun sparkline(values: DoubleArray, maxPoints: Int = 50): List<Pair<Float, Float>> {
    val valid = values.filter { !it.isNaN() }
    if (valid.isEmpty()) return emptyList()
    val min = valid.min()
    val max = valid.max()
    val range = (max - min).takeIf { it > 0 } ?: 1.0
    // 抽稀
    val step = if (values.size <= maxPoints) 1 else values.size / maxPoints
    val points = mutableListOf<Pair<Float, Float>>()
    var validIndex = 0
    for (i in values.indices step step) {
        val v = values[i]
        if (v.isNaN()) continue
        points += (validIndex.toFloat() / (valid.size - 1).coerceAtLeast(1)) to ((v - min) / range).toFloat()
        validIndex++
    }
    return points
}

// ---------------------------------------------------------------------------
// 列操作
// ---------------------------------------------------------------------------

/** 插入一列。同名时追加后缀。 */
fun List<PlotColumn>.insertColumn(col: PlotColumn): List<PlotColumn> {
    val names = map { it.name }.toMutableSet()
    var name = col.name
    var suffix = 1
    while (name in names) { name = "${col.name}_$suffix"; suffix++ }
    val rowCount = maxOfOrNull { it.rowCount } ?: 0
    val aligned = if (col.type == PlotColumnType.Numeric) {
        val padded = if (col.values.size < rowCount) col.values + DoubleArray(rowCount - col.values.size) { Double.NaN } else col.values
        col.copy(name = name, values = padded)
    } else {
        val padded = if (col.textValues.size < rowCount) col.textValues + List(rowCount - col.textValues.size) { "" } else col.textValues
        col.copy(name = name, textValues = padded)
    }
    return this + aligned
}

/** 删除指定名称的列。 */
fun List<PlotColumn>.deleteColumn(name: String): List<PlotColumn> = filterNot { it.name == name }

/** 重命名列。 */
fun List<PlotColumn>.renameColumn(oldName: String, newName: String): List<PlotColumn> =
    map { if (it.name == oldName) it.copy(name = newName) else it }

/** 插入一行空数据（所有列追加默认值）。 */
fun List<PlotColumn>.insertRow(atIndex: Int = -1): List<PlotColumn> {
    val rowCount = maxOfOrNull { it.rowCount } ?: 0
    val index = if (atIndex < 0 || atIndex > rowCount) rowCount else atIndex
    return map { col ->
        when (col.type) {
            PlotColumnType.Numeric, PlotColumnType.Integer -> {
                val newValues = DoubleArray(col.values.size + 1)
                for (i in 0 until index) newValues[i] = col.values[i]
                newValues[index] = Double.NaN
                for (i in index until col.values.size) newValues[i + 1] = col.values[i]
                col.copy(values = newValues)
            }
            PlotColumnType.Text, PlotColumnType.DateTime -> {
                col.copy(textValues = col.textValues.toMutableList().also { it.add(index, "") })
            }
        }
    }
}

/** 删除指定行。 */
fun List<PlotColumn>.deleteRow(index: Int): List<PlotColumn> {
    if (index < 0) return this
    return map { col ->
        when (col.type) {
            PlotColumnType.Numeric, PlotColumnType.Integer -> {
                if (index >= col.values.size) col
                else col.copy(values = col.values.filterIndexed { i, _ -> i != index }.toDoubleArray())
            }
            PlotColumnType.Text, PlotColumnType.DateTime -> {
                if (index >= col.textValues.size) col
                else col.copy(textValues = col.textValues.filterIndexed { i, _ -> i != index })
            }
        }
    }
}

/** 按指定列排序（升序或降序），NaN 排末尾。 */
fun List<PlotColumn>.sortByColumn(name: String, ascending: Boolean = true): List<PlotColumn> {
    val sortCol = firstOrNull { it.name == name } ?: return this
    val n = sortCol.rowCount
    if (n <= 1) return this
    val indices = when (sortCol.type) {
        PlotColumnType.Numeric, PlotColumnType.Integer -> {
            (0 until n).sortedWith { a, b ->
                val va = sortCol.values[a]
                val vb = sortCol.values[b]
                if (va.isNaN() && vb.isNaN()) 0
                else if (va.isNaN()) 1
                else if (vb.isNaN()) -1
                else if (ascending) va.compareTo(vb) else vb.compareTo(va)
            }
        }
        PlotColumnType.Text, PlotColumnType.DateTime -> {
            (0 until n).sortedWith { a, b ->
                val va = sortCol.textValues[a]
                val vb = sortCol.textValues[b]
                if (ascending) va.compareTo(vb) else vb.compareTo(va)
            }
        }
    }
    return map { col ->
        when (col.type) {
            PlotColumnType.Numeric, PlotColumnType.Integer -> col.copy(values = indices.map { col.values[it] }.toDoubleArray())
            PlotColumnType.Text, PlotColumnType.DateTime -> col.copy(textValues = indices.map { col.textValues[it] })
        }
    }
}

/** 条件筛选（mask）：保留满足 [predicate] 的行。 */
fun List<PlotColumn>.filterRows(predicate: (Map<String, Any?>) -> Boolean): List<PlotColumn> {
    val n = maxOfOrNull { it.rowCount } ?: 0
    if (n == 0) return this
    val keep = BooleanArray(n)
    for (i in 0 until n) {
        val row = this.associate { col ->
            col.name to when (col.type) {
                PlotColumnType.Numeric, PlotColumnType.Integer -> col.values.getOrNull(i)?.takeUnless { it.isNaN() }
                PlotColumnType.Text, PlotColumnType.DateTime -> col.textValues.getOrNull(i)?.takeIf { it.isNotBlank() }
            }
        }
        keep[i] = predicate(row)
    }
    return map { col ->
        when (col.type) {
            PlotColumnType.Numeric, PlotColumnType.Integer -> {
                val filtered = (0 until n).filter { keep[it] }.map { col.values[it] }.toDoubleArray()
                col.copy(values = filtered)
            }
            PlotColumnType.Text, PlotColumnType.DateTime -> {
                col.copy(textValues = (0 until n).filter { keep[it] }.map { col.textValues[it] })
            }
        }
    }
}

/** 归一化数值列到 0..1 范围。 */
fun List<PlotColumn>.normalizeColumn(name: String): List<PlotColumn> = map { col ->
    if (col.name == name && col.type == PlotColumnType.Numeric) {
        val stats = computeColumnStats(col.values)
        if (stats.count == 0 || stats.max == stats.min) col
        else {
            val range = stats.max - stats.min
            col.copy(values = DoubleArray(col.values.size) { i ->
                if (col.values[i].isNaN()) Double.NaN else (col.values[i] - stats.min) / range
            })
        }
    } else col
}

// ---------------------------------------------------------------------------
// 序列生成器
// ---------------------------------------------------------------------------

/** 等差序列：start, start+step, start+2*step, ... (count 项)。 */
fun arithmeticSequence(start: Double, step: Double, count: Int): DoubleArray =
    DoubleArray(count.coerceAtLeast(0)) { i -> start + step * i }

/** 等比序列：start, start*ratio, start*ratio², ... (count 项)。 */
fun geometricSequence(start: Double, ratio: Double, count: Int): DoubleArray =
    DoubleArray(count.coerceAtLeast(0)) { i -> start * ratio.pow(i) }

// ---------------------------------------------------------------------------
// TableElement 导入
// ---------------------------------------------------------------------------

/**
 * 从笔记 TableElement 的 cells 导入为列。
 * [headerRow] = true 时第一行作列名；[headerColumn] = true 时第一列作行标签（忽略）。
 * [rows], [columns], [cells] 直接取自 TableElement。
 */
fun importFromTable(
    rows: Int,
    columns: Int,
    cells: List<String>,
    headerRow: Boolean,
    headerColumn: Boolean,
): List<PlotColumn> {
    if (rows == 0 || columns == 0) return emptyList()
    val grid = List(rows) { r -> List(columns) { c -> cells.getOrNull(r * columns + c) ?: "" } }

    val headerPair: Pair<List<String>, Int> = if (headerRow) (grid.firstOrNull() ?: emptyList<String>()) to 1 else emptyList<String>() to 0
    val nameRow = headerPair.first
    val dataStartRow = headerPair.second
    val dataCols = if (headerColumn) 1 else 0

    val result = mutableListOf<PlotColumn>()
    for (c in dataCols until columns) {
        val name = if (headerRow) nameRow.getOrNull(c)?.ifBlank { "col${c - dataCols + 1}" } ?: "col${c - dataCols + 1}" else "col${c - dataCols + 1}"
        val rawValues = (dataStartRow until rows).map { r -> grid[r].getOrNull(c) ?: "" }
        // 尝试解析为数值
        val numeric = rawValues.map { it.trim().toDoubleOrNull() }
        if (numeric.all { it != null }) {
            result += PlotColumn(name, PlotColumnType.Numeric, numeric.map { it!! }.toDoubleArray())
        } else {
            result += PlotColumn(name, PlotColumnType.Text, textValues = rawValues)
        }
    }
    return result
}
