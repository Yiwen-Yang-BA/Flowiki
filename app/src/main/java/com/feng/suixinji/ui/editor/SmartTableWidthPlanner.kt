package com.feng.suixinji.ui.editor

import java.text.BreakIterator
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

internal enum class MarkdownCellKind { Cjk, Prose, Number, Url, Code, Mixed }

internal data class MarkdownCellMetric(
    val kind: MarkdownCellKind,
    val hardMinPx: Int,
    val preferredPx: Int,
    val maxPx: Int,
    val importance: Float,
)

internal data class MarkdownColumnProfile(
    val hardMinPx: Int,
    val preferredPx: Int,
    val maxPx: Int,
    val importance: Float,
)

internal data class MarkdownTableWidthPlan(
    val widthsPx: List<Int>,
    val horizontalScroll: Boolean,
)

/** Pure width allocator; text measurement is deliberately kept at the Compose boundary. */
internal object SmartTableWidthPlanner {
    fun classify(header: String, text: String, codeStyled: Boolean = false): MarkdownCellKind {
        val value = text.trim()
        val normalizedHeader = header.lowercase(Locale.ROOT)
        if (codeStyled) return MarkdownCellKind.Code
        if (URL_PATTERN.containsMatchIn(value)) return MarkdownCellKind.Url
        if (NUMBER_PATTERN.matches(value) || COMPACT_HEADERS.any(normalizedHeader::contains)) {
            return MarkdownCellKind.Number
        }
        val hasCjk = value.any(::isCjk)
        val hasLatin = value.any { it in 'A'..'Z' || it in 'a'..'z' }
        return when {
            hasCjk && hasLatin -> MarkdownCellKind.Mixed
            hasCjk -> MarkdownCellKind.Cjk
            value.length > 30 || PROSE_HEADERS.any(normalizedHeader::contains) -> MarkdownCellKind.Prose
            else -> MarkdownCellKind.Mixed
        }
    }

    fun aggregate(metrics: List<MarkdownCellMetric>, fallbackMinPx: Int, fallbackMaxPx: Int): MarkdownColumnProfile {
        if (metrics.isEmpty()) return MarkdownColumnProfile(fallbackMinPx, fallbackMinPx, fallbackMaxPx, 1f)
        val preferred = metrics.map { it.preferredPx }.sorted()
        val p85Index = ((preferred.lastIndex) * .85f).toInt().coerceIn(preferred.indices)
        return MarkdownColumnProfile(
            hardMinPx = metrics.maxOf { it.hardMinPx }.coerceAtMost(fallbackMaxPx),
            preferredPx = max(metrics.first().preferredPx, preferred[p85Index]).coerceAtMost(fallbackMaxPx),
            maxPx = metrics.maxOf { it.maxPx }.coerceAtMost(fallbackMaxPx),
            importance = metrics.maxOf { it.importance },
        )
    }

    fun allocate(profiles: List<MarkdownColumnProfile>, viewportPx: Int, quantumPx: Int): MarkdownTableWidthPlan {
        if (profiles.isEmpty()) return MarkdownTableWidthPlan(emptyList(), false)
        val viewport = viewportPx.coerceAtLeast(1)
        val quantum = quantumPx.coerceAtLeast(1)
        val widths = profiles.map { it.hardMinPx.coerceAtLeast(1) }.toMutableList()
        if (widths.sum() > viewport) {
            return MarkdownTableWidthPlan(
                profiles.mapIndexed { index, profile ->
                    profile.preferredPx.coerceIn(widths[index], profile.maxPx.coerceAtLeast(widths[index]))
                },
                horizontalScroll = true,
            )
        }

        var remaining = viewport - widths.sum()
        while (remaining >= quantum) {
            val target = profiles.indices
                .filter { widths[it] < profiles[it].preferredPx && widths[it] < profiles[it].maxPx }
                .maxByOrNull { index ->
                    val gap = profiles[index].preferredPx - widths[index]
                    gap.toFloat() * profiles[index].importance
                } ?: break
            val addition = min(quantum, min(remaining, profiles[target].maxPx - widths[target]))
            if (addition <= 0) break
            widths[target] += addition
            remaining -= addition
        }

        // A table that fits should visually occupy its container. Extra space is shared without
        // allowing one prose/URL column to swallow the complete tablet width.
        var cursor = 0
        while (remaining > 0 && profiles.indices.any { widths[it] < profiles[it].maxPx }) {
            val index = cursor++ % profiles.size
            val capacity = profiles[index].maxPx - widths[index]
            if (capacity <= 0) continue
            val addition = min(quantum, min(remaining, capacity))
            widths[index] += addition
            remaining -= addition
        }
        if (remaining > 0) widths[widths.lastIndex] += remaining
        return MarkdownTableWidthPlan(widths, horizontalScroll = false)
    }

    /**
     * Adds layout-only opportunities for URLs and code. Original semantic text and link targets
     * remain untouched in the AST model.
     */
    fun withSafeBreakHints(text: String, kind: MarkdownCellKind): String {
        if (kind != MarkdownCellKind.Url && kind != MarkdownCellKind.Code) return text
        if (text.isEmpty()) return text
        val graphemes = graphemeClusters(text)
        val output = StringBuilder(text.length + text.length / 8)
        var run = 0
        graphemes.forEachIndexed { index, cluster ->
            output.append(cluster)
            run++
            val next = graphemes.getOrNull(index + 1)
            val separator = cluster.lastOrNull() in SAFE_BREAK_AFTER
            val camelBoundary = cluster.lastOrNull()?.isLowerCase() == true && next?.firstOrNull()?.isUpperCase() == true
            if (separator || camelBoundary || run >= 10) {
                if (next != null) output.append('\u200B')
                run = 0
            }
        }
        return output.toString()
    }

    internal fun graphemeClusters(text: String): List<String> {
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(text)
        val result = mutableListOf<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            result += text.substring(start, end)
            start = end
            end = iterator.next()
        }
        return result
    }

    private fun isCjk(char: Char): Boolean = char.code in 0x3400..0x9FFF ||
        char.code in 0x3040..0x30FF || char.code in 0xAC00..0xD7AF

    private val SAFE_BREAK_AFTER = setOf('/', '?', '&', '=', '#', '.', '_', '-', ':', ')', ']')
    private val URL_PATTERN = Regex("(?i)(https?://|www\\.|^[a-z][a-z0-9+.-]*://)")
    private val NUMBER_PATTERN = Regex("[+\\-]?[¥$€£]?\\d[\\d,.:/%\\- ]*")
    private val COMPACT_HEADERS = listOf(
        "id", "no", "index", "status", "date", "time", "count", "price", "amount", "序号", "编号", "状态", "日期", "时间", "数量", "金额", "价格",
    )
    private val PROSE_HEADERS = listOf(
        "description", "content", "note", "answer", "reason", "summary", "描述", "说明", "内容", "备注", "答案", "原因", "摘要",
    )
}
