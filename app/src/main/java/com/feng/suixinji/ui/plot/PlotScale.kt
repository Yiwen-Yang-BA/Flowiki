package com.feng.suixinji.ui.plot

import kotlin.math.E
import kotlin.math.abs
import kotlin.math.log
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 坐标尺度变换 — 纯 Kotlin 移植自 LabPlot CartesianScale.cpp。
 *
 * 统一公式：scene = f(logical) * b + a
 * 其中 a (offset)、b (gradient) 由 logicalRange 和 sceneRange 在工厂方法中预算。
 *
 * 5 种尺度对应 LabPlot RangeT::Scale：
 * - Linear   ← scene = x * b + a
 * - Log10    ← scene = log10(x) * b + a   (要求 x > 0)
 * - Log2     ← scene = log2(x) * b + a    (要求 x > 0)
 * - Ln       ← scene = ln(x) * b + a      (要求 x > 0)
 * - Sqrt     ← scene = sqrt(x) * b + a    (要求 x >= 0)
 */
sealed interface PlotScale {
    /** 逻辑值 → 场景值（已含 offset 和 gradient）。 */
    fun map(logical: Double): Double
    /** 场景值 → 逻辑值（逆变换）。 */
    fun inverseMap(scene: Double): Double
    /** 尺度类型。 */
    val type: PlotAxisScale

    companion object {
        /**
         * 工厂方法 — 根据 [scale] 类型创建尺度变换器。
         * [logicalStart], [logicalEnd] 为逻辑数据范围；
         * [sceneStart], [sceneEnd] 为屏幕像素范围（sceneStart < sceneEnd）。
         */
        fun create(
            scale: PlotAxisScale,
            logicalStart: Double,
            logicalEnd: Double,
            sceneStart: Double,
            sceneEnd: Double,
        ): PlotScale {
            val sceneSize = sceneEnd - sceneStart
            val lStart = logicalStart.coerceAtLeast(minValidFor(scale))
            val lEnd = logicalEnd.coerceAtLeast(minValidFor(scale))
            val lDiffRaw = lEnd - lStart
            if (abs(lDiffRaw) < 1e-12) {
                // 退化区间：返回恒等线性尺度（避免除零）
                return LinearScale(sceneStart, 0.0, sceneSize / 1.0.coerceAtLeast(abs(lDiffRaw)).coerceAtLeast(1e-12))
            }
            return when (scale) {
                PlotAxisScale.Linear -> {
                    val b = sceneSize / lDiffRaw
                    val a = sceneStart - b * lStart
                    LinearScale(a, b, 0.0)
                }
                PlotAxisScale.Log10 -> {
                    val lDiff = (log10(lEnd) - log10(lStart))
                    if (abs(lDiff) < 1e-12) return LinearScale(sceneStart, 0.0, 1.0)
                    val b = sceneSize / lDiff
                    val a = sceneStart - b * log10(lStart)
                    LogScale(a, b, 10.0)
                }
                PlotAxisScale.Log2 -> {
                    val lDiff = (log2(lEnd) - log2(lStart))
                    if (abs(lDiff) < 1e-12) return LinearScale(sceneStart, 0.0, 1.0)
                    val b = sceneSize / lDiff
                    val a = sceneStart - b * log2(lStart)
                    LogScale(a, b, 2.0)
                }
                PlotAxisScale.Ln -> {
                    val lDiff = (log(E, lEnd) - log(E, lStart))
                    if (abs(lDiff) < 1e-12) return LinearScale(sceneStart, 0.0, 1.0)
                    val b = sceneSize / lDiff
                    val a = sceneStart - b * log(E, lStart)
                    LogScale(a, b, E)
                }
                PlotAxisScale.Sqrt -> {
                    val lDiff = sqrt(lEnd) - sqrt(lStart)
                    if (abs(lDiff) < 1e-12) return LinearScale(sceneStart, 0.0, 1.0)
                    val b = sceneSize / lDiff
                    val a = sceneStart - b * sqrt(lStart)
                    SqrtScale(a, b)
                }
            }
        }

        private fun minValidFor(scale: PlotAxisScale): Double = when (scale) {
            PlotAxisScale.Linear -> -Double.MAX_VALUE
            PlotAxisScale.Log10, PlotAxisScale.Log2, PlotAxisScale.Ln -> 1e-12   // 对数尺度下界
            PlotAxisScale.Sqrt -> 0.0
        }
    }
}

/** 线性尺度：scene = x * b + a */
private data class LinearScale(val a: Double, val b: Double, val c: Double) : PlotScale {
    override val type = PlotAxisScale.Linear
    override fun map(logical: Double): Double = logical * b + a
    override fun inverseMap(scene: Double): Double = (scene - a) / b
}

/**
 * 对数尺度：scene = log_base(x) * b + a   (x > 0)
 * base = 10 (Log10) | 2 (Log2) | e (Ln)
 */
private data class LogScale(val a: Double, val b: Double, val base: Double) : PlotScale {
    override val type: PlotAxisScale = when (base) {
        10.0 -> PlotAxisScale.Log10
        2.0 -> PlotAxisScale.Log2
        else -> PlotAxisScale.Ln
    }

    override fun map(logical: Double): Double {
        val v = if (logical <= 0) 1e-12 else logical
        return log(base, v) * b + a
    }

    override fun inverseMap(scene: Double): Double = base.pow((scene - a) / b)
}

/** 平方根尺度：scene = sqrt(x) * b + a   (x >= 0) */
private data class SqrtScale(val a: Double, val b: Double) : PlotScale {
    override val type = PlotAxisScale.Sqrt
    override fun map(logical: Double): Double {
        val v = if (logical < 0) 0.0 else logical
        return sqrt(v) * b + a
    }

    override fun inverseMap(scene: Double): Double {
        val t = (scene - a) / b
        return t * t
    }
}
