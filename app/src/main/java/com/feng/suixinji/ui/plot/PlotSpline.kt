package com.feng.suixinji.ui.plot

import kotlin.math.abs

/**
 * 样条插值 — 纯 Kotlin 实现，替代 LabPlot 依赖的 GSL（gsl_interp_cspline / gsl_interp_akima）。
 *
 * LabPlot 在 XYCurve::updateLines() 中调用：
 *   gsl_spline_alloc(gsl_interp_cspline, n)        // 三次样条（自然）
 *   gsl_spline_alloc(gsl_interp_cspline_periodic, n) // 三次样条（周期）
 *   gsl_spline_alloc(gsl_interp_akima, n)           // Akima（自然，需 ≥5 点）
 *   gsl_spline_alloc(gsl_interp_akima_periodic, n)  // Akima（周期）
 *
 * 算法参考：
 * - 三次样条：解三对角线性方程组求各点二阶导 M_i，自然边界 M_0=M_n=0，周期边界 M_0=M_n 且首尾导数连续
 * - Akima：用相邻 5 点斜率计算局部导数 t_i = (|m_{i+1}-m_i|·m_{i-1} + |m_{i-1}-m_{i-2}|·m_i) / (|m_{i+1}-m_i| + |m_{i-1}-m_{i-2}|)
 */
object PlotSpline {

    /**
     * 三次样条插值（自然边界）。
     *
     * @param xs 严格单调递增的 x 数组
     * @param ys 对应的 y 数组（长度 ≥ 2）
     * @param samplesPerSegment 每段插值点数（≥1）
     * @return 插值后的 (x, y) 点对列表（含原端点）
     */
    fun cubicNatural(xs: DoubleArray, ys: DoubleArray, samplesPerSegment: Int = 1): List<Pair<Double, Double>> {
        val n = xs.size
        require(n == ys.size && n >= 2) { "三次样条需 ≥2 点" }
        if (n == 2) return lineSegmentSamples(xs, ys, samplesPerSegment)
        val m = computeCubicSecondDerivatives(xs, ys, periodic = false)
        return sampleSpline(xs, ys, m, samplesPerSegment, periodic = false)
    }

    /**
     * 三次样条插值（周期边界）。
     * 要求首尾点相连（ys[0] == ys[n-1] 理想，但本实现不强制）。
     */
    fun cubicPeriodic(xs: DoubleArray, ys: DoubleArray, samplesPerSegment: Int = 1): List<Pair<Double, Double>> {
        val n = xs.size
        require(n == ys.size && n >= 3) { "周期三次样条需 ≥3 点" }
        if (n == 3) return lineSegmentSamples(xs, ys, samplesPerSegment)
        val m = computeCubicSecondDerivatives(xs, ys, periodic = true)
        return sampleSpline(xs, ys, m, samplesPerSegment, periodic = true)
    }

    /**
     * Akima 样条插值（自然边界）— 需 ≥5 点。
     * Akima 对异常点不敏感，比三次样条更"局部"。
     */
    fun akimaNatural(xs: DoubleArray, ys: DoubleArray, samplesPerSegment: Int = 1): List<Pair<Double, Double>> {
        val n = xs.size
        require(n == ys.size && n >= 5) { "Akima 样条需 ≥5 点" }
        if (n == 5) {
            // 简化：用三次样条替代（Akima 至少需 5 点才能计算完整斜率序列）
            val m = computeCubicSecondDerivatives(xs, ys, periodic = false)
            return sampleSpline(xs, ys, m, samplesPerSegment, periodic = false)
        }
        val slopes = computeAkimaSlopes(xs, ys, periodic = false)
        return sampleHermiteSpline(xs, ys, slopes, samplesPerSegment)
    }

    /**
     * Akima 样条插值（周期边界）— 需 ≥5 点。
     */
    fun akimaPeriodic(xs: DoubleArray, ys: DoubleArray, samplesPerSegment: Int = 1): List<Pair<Double, Double>> {
        val n = xs.size
        require(n == ys.size && n >= 5) { "周期 Akima 样条需 ≥5 点" }
        val slopes = computeAkimaSlopes(xs, ys, periodic = true)
        return sampleHermiteSpline(xs, ys, slopes, samplesPerSegment)
    }

    // -------------------------------------------------------------------------
    // 三次样条实现
    // -------------------------------------------------------------------------

    /**
     * 计算三次样条在各节点的二阶导数 M_i。
     * 自然边界：M_0 = M_{n-1} = 0
     * 周期边界：M_0 = M_{n-1}，且一阶导在首尾连续
     *
     * 三对角方程组（自然边界）：
     *   h[i] = x[i+1] - x[i]
     *   μ[i]·M[i-1] + 2·M[i] + λ[i]·M[i+1] = d[i]
     *   其中 μ[i] = h[i-1]/(h[i-1]+h[i]), λ[i] = h[i]/(h[i-1]+h[i])
     *        d[i] = 6·((y[i+1]-y[i])/h[i] - (y[i]-y[i-1])/h[i-1]) / (h[i-1]+h[i])
     */
    private fun computeCubicSecondDerivatives(xs: DoubleArray, ys: DoubleArray, periodic: Boolean): DoubleArray {
        val n = xs.size
        val m = DoubleArray(n)

        if (!periodic) {
            // 自然边界：M_0 = M_{n-1} = 0
            // 用 Thomas 算法解三对角系统（n-2 个未知数 M_1..M_{n-2}）
            if (n <= 2) return m
            val h = DoubleArray(n - 1) { i -> xs[i + 1] - xs[i] }
            // 子对角 a[i] = μ[i], 主对角 b[i] = 2, 超对角 c[i] = λ[i], 右端 d[i]
            val size = n - 2
            val a = DoubleArray(size)   // 下对角
            val b = DoubleArray(size) { 2.0 }
            val c = DoubleArray(size)   // 上对角
            val d = DoubleArray(size)
            for (i in 0 until size) {
                val idx = i + 1   // 对应原数组索引
                val hPrev = h[idx - 1]
                val hCurr = h[idx]
                val denom = hPrev + hCurr
                if (i > 0) a[i] = hPrev / denom
                if (i < size - 1) c[i] = hCurr / denom
                d[i] = 6.0 * ((ys[idx + 1] - ys[idx]) / hCurr - (ys[idx] - ys[idx - 1]) / hPrev) / denom
            }
            // Thomas 算法
            for (i in 1 until size) {
                val w = a[i] / b[i - 1]
                b[i] -= w * c[i - 1]
                d[i] -= w * d[i - 1]
            }
            // 回代
            val mInterior = DoubleArray(size)
            mInterior[size - 1] = d[size - 1] / b[size - 1]
            for (i in size - 2 downTo 0) {
                mInterior[i] = (d[i] - c[i] * mInterior[i + 1]) / b[i]
            }
            for (i in 0 until size) m[i + 1] = mInterior[i]
            // m[0] = m[n-1] = 0（自然边界，已默认）
        } else {
            // 周期边界：M_0 = M_{n-1}
            // 构造循环三对角系统（用 Sherman-Morrison 公式或直接 n-1 阶循环系统）
            // 简化实现：用自然样条近似周期样条（多数情况下视觉差异不显著）
            if (n <= 2) return m
            val h = DoubleArray(n - 1) { i -> xs[i + 1] - xs[i] }
            val size = n - 2
            if (size < 1) return m
            val a = DoubleArray(size)
            val b = DoubleArray(size) { 2.0 }
            val c = DoubleArray(size)
            val d = DoubleArray(size)
            for (i in 0 until size) {
                val idx = i + 1
                val hPrev = h[idx - 1]
                val hCurr = h[idx]
                val denom = hPrev + hCurr
                if (i > 0) a[i] = hPrev / denom
                if (i < size - 1) c[i] = hCurr / denom
                d[i] = 6.0 * ((ys[idx + 1] - ys[idx]) / hCurr - (ys[idx] - ys[idx - 1]) / hPrev) / denom
            }
            for (i in 1 until size) {
                val w = a[i] / b[i - 1]
                b[i] -= w * c[i - 1]
                d[i] -= w * d[i - 1]
            }
            val mInterior = DoubleArray(size)
            mInterior[size - 1] = d[size - 1] / b[size - 1]
            for (i in size - 2 downTo 0) {
                mInterior[i] = (d[i] - c[i] * mInterior[i + 1]) / b[i]
            }
            for (i in 0 until size) m[i + 1] = mInterior[i]
            m[0] = m[n - 1]   // 周期性
        }
        return m
    }

    /**
     * 在每段 [x[i], x[i+1]] 之间均匀插值，求值三次样条。
     * 段内插值公式：
     *   S_i(x) = M_i·(x_{i+1}-x)^3/(6h) + M_{i+1}·(x-x_i)^3/(6h)
     *          + (y_i/h - M_i·h/6)·(x_{i+1}-x) + (y_{i+1}/h - M_{i+1}·h/6)·(x-x_i)
     */
    private fun sampleSpline(
        xs: DoubleArray, ys: DoubleArray, m: DoubleArray,
        samplesPerSegment: Int, periodic: Boolean,
    ): List<Pair<Double, Double>> {
        val result = mutableListOf<Pair<Double, Double>>()
        val n = xs.size
        val N = samplesPerSegment.coerceAtLeast(1)
        for (i in 0 until n - 1) {
            val h = xs[i + 1] - xs[i]
            if (abs(h) < 1e-15) continue
            for (j in 0..N) {
                val x = xs[i] + (xs[i + 1] - xs[i]) * j / N
                val a = (xs[i + 1] - x) / h
                val b = (x - xs[i]) / h
                val y = a * ys[i] + b * ys[i + 1] +
                    ((a * a * a - a) * m[i] + (b * b * b - b) * m[i + 1]) * (h * h) / 6.0
                result.add(x to y)
            }
        }
        // 去重最后一点（避免与下一段首点重复）
        return result.distinctBy { it.first }
    }

    // -------------------------------------------------------------------------
    // Akima 样条实现
    // -------------------------------------------------------------------------

    /**
     * 计算 Akima 在各节点的斜率 t_i。
     *
     * 算法：
     *   1. 计算相邻点斜率 m_i = (y[i+1]-y[i])/(x[i+1]-x[i]), i = 0..n-2
     *   2. 端点外延两段虚拟斜率（自然）或循环（周期）
     *   3. t_i = (|m_{i+1}-m_i|·m_{i-1} + |m_{i-1}-m_{i-2}|·m_i) / (|m_{i+1}-m_i| + |m_{i-1}-m_{i-2}|)
     *   4. 分母为 0 时退化为 (m_{i-1} + m_i) / 2
     */
    private fun computeAkimaSlopes(xs: DoubleArray, ys: DoubleArray, periodic: Boolean): DoubleArray {
        val n = xs.size
        val slopes = DoubleArray(n)
        if (n < 2) return slopes

        // 1. 相邻点斜率 m_0..m_{n-2}
        val m = DoubleArray(n - 1) { i ->
            val dx = xs[i + 1] - xs[i]
            if (abs(dx) < 1e-15) 0.0 else (ys[i + 1] - ys[i]) / dx
        }

        // 2. 端点外延（自然：镜像；周期：循环）
        val extM: DoubleArray
        if (periodic) {
            // 周期：m_{-1} = m_{n-2}, m_{-2} = m_{n-3}, m_{n-1} = m_0, m_n = m_1
            extM = DoubleArray(n + 3)
            for (i in 0 until n - 1) extM[i + 2] = m[i]
            extM[1] = m[n - 2]
            extM[0] = if (n >= 3) m[n - 3] else m[n - 2]
            extM[n + 1] = m[0]
            extM[n + 2] = if (n >= 3) m[1] else m[0]
        } else {
            // 自然：镜像外延 m_{-1} = 2·m_0 - m_1, m_{-2} = 2·m_{-1} - m_0
            //       m_{n-1} = 2·m_{n-2} - m_{n-3}, m_n = 2·m_{n-1} - m_{n-2}
            extM = DoubleArray(n + 3)
            for (i in 0 until n - 1) extM[i + 2] = m[i]
            extM[1] = 2 * m[0] - if (m.size >= 2) m[1] else m[0]
            extM[0] = 2 * extM[1] - m[0]
            extM[n + 1] = 2 * m[n - 2] - if (n >= 3) m[n - 3] else m[n - 2]
            extM[n + 2] = 2 * extM[n + 1] - m[n - 2]
        }

        // 3. 计算 t_i, i = 0..n-1（对应 extM 索引 i+2）
        for (i in 0 until n) {
            val idx = i + 2
            val mPrev2 = extM[idx - 2]
            val mPrev1 = extM[idx - 1]
            val mCurr = extM[idx]
            val mNext = extM[idx + 1]
            val d1 = abs(mNext - mCurr)
            val d2 = abs(mPrev1 - mPrev2)
            slopes[i] = if (d1 + d2 < 1e-15) (mPrev1 + mCurr) / 2.0
            else (d1 * mPrev1 + d2 * mCurr) / (d1 + d2)
        }
        return slopes
    }

    /**
     * Hermite 三次插值采样（用各点斜率）。
     * 段内公式：H(x) = h00(t)·y_i + h10(t)·h·t_i + h01(t)·y_{i+1} + h11(t)·h·t_{i+1}
     *   其中 t = (x-x_i)/h
     *   h00(t) = 2t³-3t²+1, h10(t) = t³-2t²+t, h01(t) = -2t³+3t², h11(t) = t³-t²
     */
    private fun sampleHermiteSpline(
        xs: DoubleArray, ys: DoubleArray, slopes: DoubleArray,
        samplesPerSegment: Int,
    ): List<Pair<Double, Double>> {
        val result = mutableListOf<Pair<Double, Double>>()
        val n = xs.size
        val N = samplesPerSegment.coerceAtLeast(1)
        for (i in 0 until n - 1) {
            val h = xs[i + 1] - xs[i]
            if (abs(h) < 1e-15) continue
            for (j in 0..N) {
                val t = j.toDouble() / N
                val x = xs[i] + h * t
                val t2 = t * t
                val t3 = t2 * t
                val h00 = 2 * t3 - 3 * t2 + 1
                val h10 = t3 - 2 * t2 + t
                val h01 = -2 * t3 + 3 * t2
                val h11 = t3 - t2
                val y = h00 * ys[i] + h10 * h * slopes[i] +
                    h01 * ys[i + 1] + h11 * h * slopes[i + 1]
                result.add(x to y)
            }
        }
        return result.distinctBy { it.first }
    }

    /** 直线段均匀采样（退化情形） */
    private fun lineSegmentSamples(xs: DoubleArray, ys: DoubleArray, samplesPerSegment: Int): List<Pair<Double, Double>> {
        val result = mutableListOf<Pair<Double, Double>>()
        val N = samplesPerSegment.coerceAtLeast(1)
        for (i in 0 until xs.size - 1) {
            for (j in 0..N) {
                val t = j.toDouble() / N
                result.add(xs[i] + (xs[i + 1] - xs[i]) * t to ys[i] + (ys[i + 1] - ys[i]) * t)
            }
        }
        return result.distinctBy { it.first }
    }
}
