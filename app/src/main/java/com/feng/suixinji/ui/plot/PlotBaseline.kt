package com.feng.suixinji.ui.plot

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 基线校正算法库 — 基于 LabPlot NSL (nsl_baseline) 的纯 Kotlin 重写。
 *
 * 算法附录 §3.4 arPLS（Asymmetrically Reweighted Penalized Least Squares）：
 *   - 最小化：Q = Σ w_i (y_i - z_i)² + λ Σ (z_{i-2} - 2 z_{i-1} + z_i)²
 *     其中 w_i 为非对称权重（y > z 时权重小，y < z 时权重大）
 *   - 等价于解 (W + λ Dᵀ D) z = W y，D 为二阶差分矩阵 (n-2)×n
 *   - W 为对角阵，迭代更新：w_i = p if y_i < z_i else 1-p
 *   - λ = smoothness^10（典型 10^5..10^8），p 为终止比（典型 0.1）
 *   - 由于 Dᵀ D 是五对角带状阵，用带状求解器 O(n) 完成
 *
 * 其他方法 ← nsl_baseline_type：
 *   - minimum/maximum/mean/median：全局统计基线
 *   - endpoints：线性插值首末点
 *   - linreg：线性回归基线
 */
object PlotBaseline {

    /**
     * arPLS 基线估计。
     *
     * @param y         输入信号
     * @param smoothness λ = smoothness^10（6 → 10^6）
     * @param ratio     终止判据：权重相对变化 < ratio 时收敛
     * @param maxIter   最大迭代次数
     * @return 基线 z，与 y 同长
     */
    fun arpls(
        y: DoubleArray,
        smoothness: Int = 6,
        ratio: Double = 0.1,
        maxIter: Int = 50,
    ): DoubleArray {
        val n = y.size
        if (n < 5) return y.copyOf()
        val lambda = 10.0.pow(smoothness.toDouble())

        // 初始权重全 1
        var w = DoubleArray(n) { 1.0 }
        var z = DoubleArray(n)
        var prevW = w.copyOf()

        for (iter in 0 until maxIter) {
            // 解 (W + λ Dᵀ D) z = W y
            // Dᵀ D 是五对角带状阵：主对角 [6, ..., 6, ...]，次对角 [-4, -4]，再次 [-1, -1]
            // 这里用带状 Cholesky 求解
            z = solvePenalizedSystem(y, w, lambda)
            // 更新权重：残差 d = y - z
            // 标准做法：w_i = p if d_i < 0 else 1 - p
            // 但 LabPlot/gsl 采用基于残差分布的自适应：负残差（信号 < 基线）权重大
            val d = DoubleArray(n) { i -> y[i] - z[i] }
            // 计算 d < 0 部分的标准差作为阈值
            val negStd = runCatching {
                val negs = d.filter { it < 0 }
                if (negs.size < 2) 1e-6 else {
                    val m = negs.average()
                    sqrt(negs.sumOf { (it - m) * (it - m) } / negs.size)
                }
            }.getOrDefault(1e-6)
            val sigma = negStd.coerceAtLeast(1e-12)

            var maxChange = 0.0
            for (i in 0 until n) {
                val newWi: Double = if (d[i] > 2 * sigma) {
                    // 明显高于基线 → 权重趋零
                    0.0
                } else {
                    // 自适应指数衰减
                    val t = d[i] / (2 * sigma)
                    kotlin.math.exp(-t) / (1 + kotlin.math.exp(-t))
                }
                maxChange = max(maxChange, abs(newWi - w[i]))
                w[i] = newWi
            }
            // 归一化避免 w 全部漂移
            val wMax = w.maxOrNull() ?: 1.0
            if (wMax > 0) for (i in 0 until n) w[i] /= wMax

            if (maxChange / (prevW.maxOrNull()?.coerceAtLeast(1e-12) ?: 1.0) < ratio) break
            prevW = w.copyOf()
        }
        return z
    }

    /**
     * 解 (W + λ Dᵀ D) z = W y
     * D 是二阶差分 (n-2)×n，Dᵀ D 为 n×n 五对角带状矩阵。
     * 用带状 Cholesky 分解 O(n) 求解。
     */
    private fun solvePenalizedSystem(y: DoubleArray, w: DoubleArray, lambda: Double): DoubleArray {
        val n = y.size
        // 构造五对角带状矩阵 A = W + λ Dᵀ D
        // Dᵀ D 的非零元：
        //   主对角：[1, 5, 6, 6, ..., 6, 5, 1]
        //   ±1 对角：[-2, -4, -4, ..., -4, -2]
        //   ±2 对角：[1, 1, ..., 1]
        // 注意端点修正
        val diag = DoubleArray(n)
        val off1 = DoubleArray(n - 1)  // 次对角（i, i+1）
        val off2 = DoubleArray(n - 2)  // 再次对角（i, i+2）
        for (i in 0 until n) {
            val dtt = when {
                i == 0 || i == n - 1 -> 1.0
                i == 1 || i == n - 2 -> 5.0
                else -> 6.0
            }
            diag[i] = w[i] + lambda * dtt
        }
        for (i in 0 until n - 1) {
            val v = when {
                i == 0 || i == n - 2 -> -2.0
                else -> -4.0
            }
            off1[i] = lambda * v
        }
        for (i in 0 until n - 2) {
            off2[i] = lambda * 1.0
        }

        // 右端 b = W y
        val b = DoubleArray(n) { i -> w[i] * y[i] }

        // 带状 Cholesky 分解 A = L Lᵀ
        // 简化：用 Thomas 算法的五对角扩展
        // 这里直接用 LDLᵀ 变体
        // 为简洁起见，使用 JDK 的无依赖实现：将带状阵扩展为稠密阵再解
        // 但 n 可能很大（数千点），稠密 O(n³) 不可接受
        // 因此实现真正的五对角 LDLᵀ 求解器
        return solvePentaDiagonal(diag, off1, off2, b)
    }

    /**
     * 五对角线性系统求解（LDLᵀ 分解）。
     *
     * 矩阵结构：
     *   A[i][i]   = diag[i]
     *   A[i][i+1] = A[i+1][i] = off1[i]
     *   A[i][i+2] = A[i+2][i] = off2[i]
     *
     * 用 Crout 形式 LDLᵀ 分解，L 为下三角单位阵，带宽 2。
     */
    private fun solvePentaDiagonal(
        diag: DoubleArray,
        off1: DoubleArray,
        off2: DoubleArray,
        b: DoubleArray,
    ): DoubleArray {
        val n = diag.size
        if (n == 0) return DoubleArray(0)
        if (n == 1) return doubleArrayOf(b[0] / diag[0])

        // L 的非零元：L[i][i-2] = l2[i], L[i][i-1] = l1[i], 单位对角
        // D 为对角阵：D[i] = d[i]
        val d = DoubleArray(n)
        val l1 = DoubleArray(n)  // L[i][i-1]
        val l2 = DoubleArray(n)  // L[i][i-2]

        d[0] = diag[0]
        if (d[0] == 0.0) d[0] = 1e-20
        if (n > 1) {
            l1[1] = off1[0] / d[0]
            d[1] = diag[1] - l1[1] * l1[1] * d[0]
            if (d[1] == 0.0) d[1] = 1e-20
        }
        for (i in 2 until n) {
            l2[i] = off2[i - 2] / d[i - 2]
            l1[i] = (off1[i - 1] - l2[i] * l1[i - 1] * d[i - 2]) / d[i - 1]
            d[i] = diag[i] - l1[i] * l1[i] * d[i - 1] - l2[i] * l2[i] * d[i - 2]
            if (d[i] == 0.0) d[i] = 1e-20
        }

        // 解 L y = b
        val y2 = DoubleArray(n)
        y2[0] = b[0]
        if (n > 1) y2[1] = b[1] - l1[1] * y2[0]
        for (i in 2 until n) {
            y2[i] = b[i] - l1[i] * y2[i - 1] - l2[i] * y2[i - 2]
        }
        // 解 D z = y2
        for (i in 0 until n) y2[i] /= d[i]
        // 解 Lᵀ x = y2（反向回代）
        val x = DoubleArray(n)
        x[n - 1] = y2[n - 1]
        if (n > 1) x[n - 2] = y2[n - 2] - l1[n - 1] * x[n - 1]
        for (i in n - 3 downTo 0) {
            x[i] = y2[i] - l1[i + 1] * x[i + 1] - l2[i + 2] * x[i + 2]
        }
        return x
    }

    // ===========================================================================
    // 简单基线方法 ← nsl_baseline_type
    // ===========================================================================

    /** 全局最小值基线（常数） */
    fun minimumBaseline(y: DoubleArray): DoubleArray {
        val m = y.minOrNull() ?: 0.0
        return DoubleArray(y.size) { m }
    }

    /** 全局最大值基线（常数） */
    fun maximumBaseline(y: DoubleArray): DoubleArray {
        val m = y.maxOrNull() ?: 0.0
        return DoubleArray(y.size) { m }
    }

    /** 全局均值基线（常数） */
    fun meanBaseline(y: DoubleArray): DoubleArray {
        val m = if (y.isEmpty()) 0.0 else y.average()
        return DoubleArray(y.size) { m }
    }

    /** 全局中位数基线（常数） */
    fun medianBaseline(y: DoubleArray): DoubleArray {
        val m = if (y.isEmpty()) 0.0 else y.sorted().let { s ->
            val mid = s.size / 2
            if (s.size % 2 == 0) (s[mid - 1] + s[mid]) / 2 else s[mid]
        }
        return DoubleArray(y.size) { m }
    }

    /** 端点线性插值基线：连接首末点的直线 */
    fun endpointsBaseline(y: DoubleArray): DoubleArray {
        val n = y.size
        if (n < 2) return y.copyOf()
        val y0 = y[0]; val y1 = y[n - 1]
        return DoubleArray(n) { i -> y0 + (y1 - y0) * i / (n - 1) }
    }

    /** 线性回归基线：对 y 关于索引做最小二乘直线拟合 */
    fun linregBaseline(y: DoubleArray): DoubleArray {
        val n = y.size
        if (n < 2) return y.copyOf()
        val xs = DoubleArray(n) { it.toDouble() }
        val mx = xs.average()
        val my = y.average()
        var num = 0.0; var den = 0.0
        for (i in 0 until n) {
            num += (xs[i] - mx) * (y[i] - my)
            den += (xs[i] - mx) * (xs[i] - mx)
        }
        val slope = if (den != 0.0) num / den else 0.0
        val intercept = my - slope * mx
        return DoubleArray(n) { i -> intercept + slope * i }
    }

    /**
     * 通用基线估计分发器。
     *
     * @param method arpls / minimum / maximum / mean / median / endpoints / linreg
     */
    fun compute(y: DoubleArray, method: String, smoothness: Int, ratio: Double, maxIter: Int): DoubleArray =
        when (method) {
            "arpls" -> arpls(y, smoothness, ratio, maxIter)
            "minimum" -> minimumBaseline(y)
            "maximum" -> maximumBaseline(y)
            "mean" -> meanBaseline(y)
            "median" -> medianBaseline(y)
            "endpoints" -> endpointsBaseline(y)
            "linreg" -> linregBaseline(y)
            else -> arpls(y, smoothness, ratio, maxIter)
        }
}
