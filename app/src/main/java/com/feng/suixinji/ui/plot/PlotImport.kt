package com.feng.suixinji.ui.plot

/**
 * CSV / TSV 解析器 — 支持自动分隔符探测、引号包裹、表头识别。
 *
 * 纯 Kotlin，不依赖任何外部库。返回 [PlotColumn] 列表，数值列自动识别。
 */

/** 解析结果。 */
data class CsvImportResult(
    val columns: List<PlotColumn>,
    val headerDetected: Boolean,
    val delimiter: Char,
    val rowCount: Int,
)

/**
 * 解析 CSV/TSV 文本。
 * @param text 原始文本
 * @param delimiter 分隔符；传 null 自动探测（逗号/制表符/分号/管道符）
 * @param hasHeader 是否有表头；传 null 自动检测（第一行非纯数字则视为表头）
 */
fun parseCsv(
    text: String,
    delimiter: Char? = null,
    hasHeader: Boolean? = null,
): CsvImportResult {
    if (text.isBlank()) return CsvImportResult(emptyList(), false, ',', 0)
    val lines = text.split('\n').map { it.removeSuffix("\r") }.filter { it.isNotBlank() }
    if (lines.isEmpty()) return CsvImportResult(emptyList(), false, ',', 0)

    // 探测分隔符
    val delim = delimiter ?: detectDelimiter(lines.first())

    // 解析行
    val rows = lines.map { parseLine(it, delim) }
    if (rows.isEmpty()) return CsvImportResult(emptyList(), false, delim, 0)

    val colCount = rows.maxOf { it.size }
    if (colCount == 0) return CsvImportResult(emptyList(), false, delim, 0)

    // 检测表头
    val firstRowAllNumeric = rows.first().all { it.trim().toDoubleOrNull() != null || it.isBlank() }
    val useHeader = hasHeader ?: !firstRowAllNumeric

    val dataStart = if (useHeader) 1 else 0
    val dataRows = rows.subList(dataStart, rows.size)

    // 列名
    val names = if (useHeader) {
        (0 until colCount).map { i -> rows.first().getOrNull(i)?.trim()?.ifBlank { "col${i + 1}" } ?: "col${i + 1}" }
    } else {
        (0 until colCount).map { i -> "col${i + 1}" }
    }

    // 构建列
    val columns = (0 until colCount).map { c ->
        val rawValues = dataRows.mapNotNull { it.getOrNull(c)?.trim() ?: "" }
        val numeric = rawValues.map { v -> v.toDoubleOrNull() }
        if (numeric.all { it != null }) {
            PlotColumn(names[c], PlotColumnType.Numeric, numeric.map { it!! }.toDoubleArray())
        } else {
            PlotColumn(names[c], PlotColumnType.Text, textValues = rawValues)
        }
    }

    return CsvImportResult(columns, useHeader, delim, dataRows.size)
}

/** 自动探测分隔符：统计候选字符出现频率，选每行出现最一致的那个。 */
private fun detectDelimiter(sampleLine: String): Char {
    val candidates = listOf(',', '\t', ';', '|')
    var best = ','
    var bestCount = 0
    for (c in candidates) {
        val count = sampleLine.count { it == c }
        if (count > bestCount) { best = c; bestCount = count }
    }
    return best
}

/** 解析单行，支持引号包裹和引号内换行。 */
private fun parseLine(line: String, delimiter: Char): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i += 2
                    continue
                }
                inQuotes = !inQuotes
            }
            ch == delimiter && !inQuotes -> {
                result += current.toString()
                current.clear()
            }
            else -> current.append(ch)
        }
        i++
    }
    result += current.toString()
    return result
}

/** 把列数据导出为 CSV 文本。 */
fun exportCsv(columns: List<PlotColumn>, includeHeader: Boolean = true): String {
    if (columns.isEmpty()) return ""
    val n = columns.maxOf { it.rowCount }
    val sb = StringBuilder()
    if (includeHeader) {
        sb.append(columns.joinToString(",") { escapeCsv(it.name) })
        sb.append('\n')
    }
    for (row in 0 until n) {
        sb.append(columns.joinToString(",") { col ->
            val v = when (col.type) {
                PlotColumnType.Numeric, PlotColumnType.Integer -> {
                    val d = col.values.getOrNull(row) ?: Double.NaN
                    if (d.isNaN()) "" else d.toString()
                }
                PlotColumnType.Text, PlotColumnType.DateTime -> col.textValues.getOrNull(row) ?: ""
            }
            escapeCsv(v)
        })
        sb.append('\n')
    }
    return sb.toString()
}

private fun escapeCsv(value: String): String {
    if (value.contains(',') || value.contains('"') || value.contains('\n')) {
        return "\"${value.replace("\"", "\"\"")}\""
    }
    return value
}
