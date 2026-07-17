package com.feng.suixinji.ui.plot

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 回归分析算法库 — 基于 LabPlot NSL (nsl_fit) 的纯 Kotlin 重写。
 *
 * 算法附录 §3.1 多项式最小二乘：
 *   - 构造 Vandermonde 矩阵 V（n×(d+1)），V[i][j] = x_i^j
 *   - 解正规方程 (Vᵀ V) c = Vᵀ y，用高斯消元 + 部分主元
 *   - 加权版本：V[i][j] *= √w_i, y_i *= √w_i
 *
 * 算法附录 §3.2 Levenberg-Marquardt（非线性拟合）：
 *   - 残差 r_i = y_i - f(x_i, p)
 *   - 雅可比 J[i][j] = ∂r_i/∂p_j ≈ (r(p+δ e_j) - r(p)) / δ  （前向差分）
 *   - 正规方程 (Jᵀ J + λ diag(Jᵀ J)) Δp = Jᵀ r
 *   - λ 自适应：若 χ² 下降则 λ /= 10，否则 λ *= 10
 *   - 收敛条件：|Δp| < eps，或 χ² 变化 < eps，或达最大迭代
 *
 * 对齐 LabPlot 模型枚举：
 *   - nsl_fit_model_type_basic: Polynomial/Power/Exponential/InverseExponential/Fourier
 *   - nsl_fit_model_type_peak: Gaussian/Lorentz/Sech/Logistic/Voigt/PseudoVoigt1
 *   - nsl_fit_model_type_growth: Atan/Tanh/AlgebraicSigmoid/Sigmoid/Erf/Hill/Gompertz/Gudermann
 *
 * 权重类型 ← nsl_fit_weight_type:
 *   No(w=1) / Instrumental(w=1/σ²) / Direct(w=σ) / Inverse(w=1/σ)
 *   Statistical(w=1/y) / StatisticalFit(w=1/Y) / Relative(w=1/y²) / RelativeFit(w=1/Y²)
 */
object PlotFit {

    /** 默认收敛阈值 */
    const val DEFAULT_EPS = 1e-6

    /** 默认最大迭代次数 */
    const val DEFAULT_MAX_ITER = 500

    // -------------------------------------------------------------------------
    // 多项式最小二乘 — 直接解法，无需初值
    // -------------------------------------------------------------------------

    /**
     * 多项式拟合：y ≈ c0 + c1 x + c2 x² + ... + cd x^d
     *
     * @param xs      自变量
     * @param ys      因变量
     * @param degree  阶数 d（≥0）
     * @param weights 可选权重（长度同 xs），通常为 1/σ²
     * @return [FitResult]，参数下标 0..d 对应升幂系数
     */
    fun fitPolynomial(
        xs: DoubleArray,
        ys: DoubleArray,
        degree: Int,
        weights: DoubleArray? = null,
    ): FitResult {
        val n = min(xs.size, ys.size)
        require(n > degree) { "数据点数 $n 必须大于阶数 $degree" }
        val d = degree.coerceAtLeast(0)
        val w = weights ?: DoubleArray(n) { 1.0 }

        // 1. 构造正规方程 (Vᵀ V) c = Vᵀ y — 矩阵 A=(d+1)×(d+1), 向量 b=(d+1)
        //    A[j][k] = Σ w_i * x_i^(j+k), b[j] = Σ w_i * y_i * x_i^j
        val size = d + 1
        val a = Array(size) { DoubleArray(size) }
        val b = DoubleArray(size)
        // 预计算 x^j 表，避免重复求幂
        val xPow = Array(n) { DoubleArray(size) }
        for (i in 0 until n) {
            xPow[i][0] = 1.0
            for (j in 1 until size) xPow[i][j] = xPow[i][j - 1] * xs[i]
        }
        for (j in 0 until size) {
            for (k in 0 until size) {
                var sum = 0.0
                for (i in 0 until n) sum += w[i] * xPow[i][j] * xPow[i][k]
                a[j][k] = sum
            }
            var sum = 0.0
            for (i in 0 until n) sum += w[i] * ys[i] * xPow[i][j]
            b[j] = sum
        }

        // 2. 高斯消元 + 部分主元
        val params = solveLinearSystem(a, b) ?: return failedResult(BasicModels.Polynomial(d), n, "正规方程奇异，可能数据点过少或阶数过高")

        // 3. 计算残差与统计量
        val predicted = DoubleArray(n) { i -> evaluatePolynomial(params, xs[i]) }
        return buildResult(BasicModels.Polynomial(d), params, xs, ys, predicted, 0, true, "收敛")
    }

    /** 求值多项式 p(x) = Σ params[j] * x^j */
    fun evaluatePolynomial(params: DoubleArray, x: Double): Double {
        // Horner 法
        var r = 0.0
        for (j in params.indices.reversed()) r = r * x + params[j]
        return r
    }

    // -------------------------------------------------------------------------
    // Levenberg-Marquardt 非线性拟合
    // -------------------------------------------------------------------------

    /**
     * 非线性拟合（Levenberg-Marquardt + 数值雅可比）。
     *
     * @param xs            自变量
     * @param ys            因变量
     * @param model         拟合模型
     * @param initialParams 初始参数
     * @param weights       可选权重
     * @param maxIterations 最大迭代次数
     * @param eps           收敛阈值
     */
    fun fitNonlinear(
        xs: DoubleArray,
        ys: DoubleArray,
        model: FitModel,
        initialParams: DoubleArray,
        weights: DoubleArray? = null,
        maxIterations: Int = DEFAULT_MAX_ITER,
        eps: Double = DEFAULT_EPS,
    ): FitResult {
        val n = min(xs.size, ys.size)
        val p = initialParams.size
        require(n >= p) { "数据点数 $n 必须不少于参数数 $p" }
        val w = weights ?: DoubleArray(n) { 1.0 }

        val params = initialParams.copyOf()
        var lambda = 1e-3
        var iter = 0
        var converged = false
        var message = "达最大迭代次数"

        // 当前残差与 χ²
        var residuals = residuals(model, params, xs, ys, n)
        var chiSq = chiSquared(residuals, w)

        while (iter < maxIterations) {
            // 1. 数值雅可比 J[i][j] = ∂r_i/∂p_j
            val jacobian = Array(n) { DoubleArray(p) }
            val delta = max(eps, 1e-8)  // 数值差分步长
            for (j in 0 until p) {
                val paramsPlus = params.copyOf().also { it[j] += delta }
                val rPlus = residuals(model, paramsPlus, xs, ys, n)
                for (i in 0 until n) {
                    jacobian[i][j] = (rPlus[i] - residuals[i]) / delta
                }
            }

            // 2. 构造 Jᵀ W J + λ diag(Jᵀ W J)，右端 Jᵀ W r
            //    残差 r = y - f，下降方向 Δp 解 (JᵀWJ + λD) Δp = JᵀW r
            //    注意 LabPlot/gsl 用 r=f-y 时方向相反；这里统一用 r=y-f，Δp 使 χ² 下降
            val a = Array(p) { DoubleArray(p) }
            val b = DoubleArray(p)
            for (j in 0 until p) {
                for (k in 0 until p) {
                    var sum = 0.0
                    for (i in 0 until n) sum += jacobian[i][j] * jacobian[i][k] * w[i]
                    a[j][k] = sum
                }
                var sum = 0.0
                for (i in 0 until n) sum += jacobian[i][j] * residuals[i] * w[i]
                b[j] = sum
            }
            // 加 λ 阻尼（对角线放大）
            val diag = DoubleArray(p) { j -> a[j][j] }
            for (j in 0 until p) a[j][j] += lambda * diag[j]

            // 3. 解 Δp
            val deltaP = solveLinearSystem(a, b)
            if (deltaP == null) {
                lambda *= 10.0
                if (lambda > 1e12) { message = "矩阵奇异，无法继续"; break }
                iter++; continue
            }

            // 4. 试探新参数
            val newParams = DoubleArray(p) { j -> params[j] + deltaP[j] }
            val newResiduals = residuals(model, newParams, xs, ys, n)
            val newChiSq = chiSquared(newResiduals, w)

            // 5. 接受/拒绝
            if (newChiSq < chiSq) {
                // 下降
                val stepNorm = deltaP.norm()
                val relChange = if (chiSq > 0.0) abs(chiSq - newChiSq) / chiSq else 0.0
                for (j in 0 until p) params[j] = newParams[j]
                residuals = newResiduals
                chiSq = newChiSq
                lambda = max(lambda / 10.0, 1e-12)
                iter++
                if (stepNorm < eps || relChange < eps) {
                    converged = true
                    message = "收敛"
                    break
                }
            } else {
                // 上升，增大 λ
                lambda *= 10.0
                if (lambda > 1e12) { message = "λ 爆栅，无法下降"; break }
                iter++
            }
        }

        val predicted = DoubleArray(n) { i -> model.evaluate(params, xs[i]) }
        return buildResult(model, params, xs, ys, predicted, iter, converged, message)
    }

    // -------------------------------------------------------------------------
    // 权重计算 ← nsl_fit_weight_type
    // -------------------------------------------------------------------------

    /**
     * 按 [FitWeightType] 计算每个数据点的权重。
     *
     * @param errors 可选误差列（Instrumental/Direct/Inverse 用），长度同 xs，单位与 y 相同
     * @param fitY   拟合值（StatisticalFit/RelativeFit 用），传 null 时退化为 Statistical/Relative
     */
    fun computeWeights(
        type: FitWeightType,
        ys: DoubleArray,
        errors: DoubleArray? = null,
        fitY: DoubleArray? = null,
    ): DoubleArray {
        val n = ys.size
        return when (type) {
            FitWeightType.No -> DoubleArray(n) { 1.0 }
            FitWeightType.Instrumental -> {
                if (errors == null) DoubleArray(n) { 1.0 }
                else DoubleArray(n) { i ->
                    val s = if (errors[i] > 0.0) errors[i] else 1.0
                    1.0 / (s * s)
                }
            }
            FitWeightType.Direct -> {
                if (errors == null) DoubleArray(n) { 1.0 }
                else DoubleArray(n) { i -> if (errors[i] > 0.0) errors[i] else 1.0 }
            }
            FitWeightType.Inverse -> {
                if (errors == null) DoubleArray(n) { 1.0 }
                else DoubleArray(n) { i -> if (errors[i] > 0.0) 1.0 / errors[i] else 1.0 }
            }
            FitWeightType.Statistical -> DoubleArray(n) { i ->
                val y = if (ys[i] != 0.0) abs(ys[i]) else 1.0
                1.0 / y
            }
            FitWeightType.StatisticalFit -> {
                if (fitY == null) DoubleArray(n) { i ->
                    val y = if (ys[i] != 0.0) abs(ys[i]) else 1.0
                    1.0 / y
                } else DoubleArray(n) { i ->
                    val y = if (fitY[i] != 0.0) abs(fitY[i]) else 1.0
                    1.0 / y
                }
            }
            FitWeightType.Relative -> DoubleArray(n) { i ->
                val y = if (ys[i] != 0.0) abs(ys[i]) else 1.0
                1.0 / (y * y)
            }
            FitWeightType.RelativeFit -> {
                if (fitY == null) DoubleArray(n) { i ->
                    val y = if (ys[i] != 0.0) abs(ys[i]) else 1.0
                    1.0 / (y * y)
                } else DoubleArray(n) { i ->
                    val y = if (fitY[i] != 0.0) abs(fitY[i]) else 1.0
                    1.0 / (y * y)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 内部工具
    // -------------------------------------------------------------------------

    private fun residuals(
        model: FitModel,
        params: DoubleArray,
        xs: DoubleArray,
        ys: DoubleArray,
        n: Int,
    ): DoubleArray = DoubleArray(n) { i -> ys[i] - model.evaluate(params, xs[i]) }

    private fun chiSquared(residuals: DoubleArray, weights: DoubleArray): Double {
        var s = 0.0
        for (i in residuals.indices) {
            val r = residuals[i]
            s += weights[i] * r * r
        }
        return s
    }

    private fun DoubleArray.norm(): Double {
        var s = 0.0
        for (v in this) s += v * v
        return sqrt(s)
    }

    /** 高斯消元 + 部分主元，解 A x = b。失败返回 null。 */
    private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { a[it].copyOf() }
        val rhs = b.copyOf()
        for (col in 0 until n) {
            // 主元
            var pivot = col
            var maxVal = abs(m[col][col])
            for (r in col + 1 until n) {
                val v = abs(m[r][col])
                if (v > maxVal) { maxVal = v; pivot = r }
            }
            if (maxVal < 1e-14) return null
            if (pivot != col) {
                val tr = m[col]; m[col] = m[pivot]; m[pivot] = tr
                val tv = rhs[col]; rhs[col] = rhs[pivot]; rhs[pivot] = tv
            }
            // 消元
            val piv = m[col][col]
            for (r in col + 1 until n) {
                val factor = m[r][col] / piv
                if (factor == 0.0) continue
                for (c in col until n) m[r][c] -= factor * m[col][c]
                rhs[r] -= factor * rhs[col]
            }
        }
        // 回代
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var s = rhs[r]
            for (c in r + 1 until n) s -= m[r][c] * x[c]
            x[r] = s / m[r][r]
        }
        return x
    }

    /** 构造拟合结果 + 统计量 */
    private fun buildResult(
        model: FitModel,
        params: DoubleArray,
        xs: DoubleArray,
        ys: DoubleArray,
        predicted: DoubleArray,
        iterations: Int,
        converged: Boolean,
        message: String,
    ): FitResult {
        val n = min(xs.size, ys.size)
        val residuals = DoubleArray(n) { i -> ys[i] - predicted[i] }
        val yMean = ys.average()
        var ssTot = 0.0
        var ssRes = 0.0
        for (i in 0 until n) {
            ssTot += (ys[i] - yMean) * (ys[i] - yMean)
            ssRes += residuals[i] * residuals[i]
        }
        val rSq = if (ssTot > 0.0) 1.0 - ssRes / ssTot else 1.0
        val p = params.size
        val adjRSq = if (n - p - 1 > 0) 1.0 - (1.0 - rSq) * (n - 1) / (n - p - 1) else rSq
        val rmse = if (n > 0) sqrt(ssRes / n) else 0.0
        var mae = 0.0
        for (r in residuals) mae += abs(r)
        mae /= n.coerceAtLeast(1)
        // AIC = n*ln(SSRes/n) + 2k ; BIC = n*ln(SSRes/n) + k*ln(n)
        val aic = if (ssRes > 0.0 && n > 0) n * ln(ssRes / n) + 2 * p else 0.0
        val bic = if (ssRes > 0.0 && n > 0) n * ln(ssRes / n) + p * ln(n.toDouble()) else 0.0
        return FitResult(
            modelName = model.name,
            paramNames = model.paramNames,
            params = params,
            residuals = residuals,
            rSquared = rSq,
            adjustedRSquared = adjRSq,
            rmse = rmse,
            mae = mae,
            aic = aic,
            bic = bic,
            iterations = iterations,
            converged = converged,
            message = message,
        )
    }

    private fun failedResult(model: FitModel, n: Int, message: String): FitResult = FitResult(
        modelName = model.name,
        paramNames = model.paramNames,
        params = DoubleArray(model.paramNames.size),
        residuals = DoubleArray(n),
        rSquared = 0.0,
        adjustedRSquared = 0.0,
        rmse = 0.0,
        mae = 0.0,
        aic = 0.0,
        bic = 0.0,
        iterations = 0,
        converged = false,
        message = message,
    )
}

// ===========================================================================
// 拟合模型接口 — 用于非线性拟合
// ===========================================================================

/**
 * 拟合模型接口 — 子类用 data object 表示具体模型。
 *
 * 对齐 LabPlot:
 * - [BasicModels.Polynomial]    ← nsl_fit_model_polynomial
 * - [BasicModels.Power]         ← nsl_fit_model_power
 * - [BasicModels.Exponential]   ← nsl_fit_model_exponential
 * - [BasicModels.InverseExp]    ← nsl_fit_model_inverse_exponential
 * - [BasicModels.Fourier]       ← nsl_fit_model_fourier
 * - [PeakModels.Gaussian]       ← nsl_fit_model_gaussian
 * - [PeakModels.Lorentz]        ← nsl_fit_model_lorentz
 * - [PeakModels.Sech]           ← nsl_fit_model_sech
 * - [PeakModels.Logistic]       ← nsl_fit_model_logistic
 * - [PeakModels.Voigt]          ← nsl_fit_model_voigt
 * - [PeakModels.PseudoVoigt1]   ← nsl_fit_model_pseudovoigt1
 * - [GrowthModels.Atan]         ← nsl_fit_model_atan
 * - [GrowthModels.Tanh]         ← nsl_fit_model_tanh
 * - [GrowthModels.AlgebraicSigmoid] ← nsl_fit_model_alg_sigmoid
 * - [GrowthModels.Sigmoid]      ← nsl_fit_model_sigmoid
 * - [GrowthModels.Erf]          ← nsl_fit_model_erf
 * - [GrowthModels.Hill]         ← nsl_fit_model_hill
 * - [GrowthModels.Gompertz]     ← nsl_fit_model_gompertz
 * - [GrowthModels.Gudermann]    ← nsl_fit_model_gudermann
 */
interface FitModel {
    /** 模型名称（用于显示） */
    val name: String
    /** 参数名列表（用于显示系数表） */
    val paramNames: List<String>
    /** 求值 f(x, p) */
    fun evaluate(params: DoubleArray, x: Double): Double
    /** 启发式初值估计（基于数据范围） */
    fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray

    companion object {
        /** 按 category + tag 查找模型 */
        fun fromTag(category: FitModelCategory, tag: String): FitModel = when (category) {
            FitModelCategory.Basic -> when (tag) {
                BasicModels.Power.tag -> BasicModels.Power
                BasicModels.Exponential.tag -> BasicModels.Exponential
                BasicModels.InverseExp.tag -> BasicModels.InverseExp
                BasicModels.Fourier.tag -> BasicModels.Fourier
                else -> BasicModels.Polynomial(tag.toIntOrNull()?.coerceAtLeast(1) ?: 2)
            }
            FitModelCategory.Peak -> when (tag) {
                PeakModels.Lorentz.tag -> PeakModels.Lorentz
                PeakModels.Sech.tag -> PeakModels.Sech
                PeakModels.Logistic.tag -> PeakModels.Logistic
                PeakModels.Voigt.tag -> PeakModels.Voigt
                PeakModels.PseudoVoigt1.tag -> PeakModels.PseudoVoigt1
                else -> PeakModels.Gaussian
            }
            FitModelCategory.Growth -> when (tag) {
                GrowthModels.Atan.tag -> GrowthModels.Atan
                GrowthModels.Tanh.tag -> GrowthModels.Tanh
                GrowthModels.AlgebraicSigmoid.tag -> GrowthModels.AlgebraicSigmoid
                GrowthModels.Sigmoid.tag -> GrowthModels.Sigmoid
                GrowthModels.Erf.tag -> GrowthModels.Erf
                GrowthModels.Hill.tag -> GrowthModels.Hill
                GrowthModels.Gompertz.tag -> GrowthModels.Gompertz
                GrowthModels.Gudermann.tag -> GrowthModels.Gudermann
                else -> GrowthModels.Sigmoid
            }
            FitModelCategory.Distribution -> PeakModels.Gaussian  // 占位
            FitModelCategory.Custom -> BasicModels.Polynomial(1)  // 占位
        }
    }
}

// ===========================================================================
// 基础模型 ← nsl_fit_model_type_basic
// ===========================================================================

object BasicModels {

    /** 多项式 p(x) = c0 + c1 x + ... + c_{n} x^n */
    data class Polynomial(val degree: Int = 2) : FitModel {
        override val name: String = "多项式($degree 次)"
        override val paramNames: List<String> = List(degree + 1) { i -> "c$i" }
        override fun evaluate(params: DoubleArray, x: Double): Double {
            var r = 0.0
            for (j in params.indices.reversed()) r = r * x + params[j]
            return r
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            // 用多项式最小二乘估计初值
            val res = PlotFit.fitPolynomial(xs, ys, degree)
            return res.params
        }
        val tag: String = "poly_$degree"
    }

    /** 幂函数 p(x) = a * x^b */
    object Power : FitModel {
        override val name = "幂函数 a·x^b"
        override val paramNames = listOf("a", "b")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val b = params[1]
            if (x <= 0.0) return 0.0
            return a * x.pow(b)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            // 线性化：ln y = ln a + b ln x
            val n = min(xs.size, ys.size)
            val lxs = mutableListOf<Double>(); val lys = mutableListOf<Double>()
            for (i in 0 until n) {
                if (xs[i] > 0 && ys[i] > 0) { lxs.add(ln(xs[i])); lys.add(ln(ys[i])) }
            }
            if (lxs.size < 2) return doubleArrayOf(1.0, 1.0)
            val slope = linearSlope(lxs.toDoubleArray(), lys.toDoubleArray())
            val intercept = linearIntercept(lxs.toDoubleArray(), lys.toDoubleArray())
            return doubleArrayOf(exp(intercept), slope)
        }
        const val tag = "power"
    }

    /** 指数 p(x) = a * exp(b x) */
    object Exponential : FitModel {
        override val name = "指数 a·exp(b·x)"
        override val paramNames = listOf("a", "b")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            return params[0] * exp(params[1] * x)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            val lxs = mutableListOf<Double>(); val lys = mutableListOf<Double>()
            for (i in 0 until n) {
                if (ys[i] > 0) { lxs.add(xs[i]); lys.add(ln(ys[i])) }
            }
            if (lxs.size < 2) return doubleArrayOf(1.0, 0.1)
            val slope = linearSlope(lxs.toDoubleArray(), lys.toDoubleArray())
            val intercept = linearIntercept(lxs.toDoubleArray(), lys.toDoubleArray())
            return doubleArrayOf(exp(intercept), slope)
        }
        const val tag = "exp"
    }

    /** 逆指数 p(x) = a*(1 - exp(b x)) + c */
    object InverseExp : FitModel {
        override val name = "逆指数 a·(1-exp(b·x))+c"
        override val paramNames = listOf("a", "b", "c")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            return params[0] * (1 - exp(params[1] * x)) + params[2]
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val yMax = ys.maxOrNull() ?: 1.0
            val yMin = ys.minOrNull() ?: 0.0
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            return doubleArrayOf(yMax - yMin, if (xRange > 0) 1.0 / xRange else 1.0, yMin)
        }
        const val tag = "inv_exp"
    }

    /** 傅里叶 p(x) = a0 + a1·cos(ω x) + b1·sin(ω x) */
    object Fourier : FitModel {
        override val name = "傅里叶 a0+a1cos(ωx)+b1sin(ωx)"
        override val paramNames = listOf("a0", "a1", "b1", "omega")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            return params[0] + params[1] * kotlin.math.cos(params[3] * x) + params[2] * kotlin.math.sin(params[3] * x)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val mean = ys.average()
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val omega = if (xRange > 0) 2 * PI / xRange else 1.0
            val amp = (ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)
            return doubleArrayOf(mean, amp / 2, 0.0, omega)
        }
        const val tag = "fourier"
    }
}

// ===========================================================================
// 峰值模型 ← nsl_fit_model_type_peak
// ===========================================================================

object PeakModels {

    /** 高斯 p(x) = a/(√(2π)·s) · exp(-((x-μ)/s)²/2) */
    object Gaussian : FitModel {
        override val name = "高斯 a/(√(2π)s)·exp(-((x-μ)/s)²/2)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            return a / (sqrt(2 * PI) * s) * exp(-((x - mu) / s).pow(2) / 2)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            // 估计半高宽 → sigma
            val halfMax = maxY / 2
            var left = mu; var right = mu
            for (i in 0 until n) {
                if (ys[i] >= halfMax) {
                    if (xs[i] < left) left = xs[i]
                    if (xs[i] > right) right = xs[i]
                }
            }
            val fwhm = (right - left).coerceAtLeast((xs.maxOrNull() ?: 1.0) * 0.01)
            val sigma = fwhm / 2.3548  // 2√(2ln2)
            val area = maxY * sigma * sqrt(2 * PI)
            return doubleArrayOf(area, mu, sigma)
        }
        const val tag = "gaussian"
    }

    /** 洛伦兹 p(x) = (a/π) · s/(s²+(x-μ)²) */
    object Lorentz : FitModel {
        override val name = "洛伦兹 (a/π)·s/(s²+(x-μ)²)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            return a / PI * s / (s * s + (x - mu) * (x - mu))
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            val halfMax = maxY / 2
            var left = mu; var right = mu
            for (i in 0 until n) {
                if (ys[i] >= halfMax) {
                    if (xs[i] < left) left = xs[i]
                    if (xs[i] > right) right = xs[i]
                }
            }
            val fwhm = (right - left).coerceAtLeast((xs.maxOrNull() ?: 1.0) * 0.01)
            val sigma = fwhm / 2
            val area = maxY * PI * sigma
            return doubleArrayOf(area, mu, sigma)
        }
        const val tag = "lorentz"
    }

    /** 双曲正割 p(x) = (a/π/s) · sech((x-μ)/s) */
    object Sech : FitModel {
        override val name = "双曲正割 (a/πs)·sech((x-μ)/s)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            val z = (x - mu) / s
            return a / PI / s / kotlin.math.cosh(z)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val s = (xRange / 10).coerceAtLeast(1e-3)
            val a = maxY * PI * s
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "sech"
    }

    /** 逻辑斯谛 p(x) = (a/(4s)) · sech²((x-μ)/(2s)) */
    object Logistic : FitModel {
        override val name = "逻辑斯谛 (a/4s)·sech²((x-μ)/2s)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            val z = (x - mu) / (2 * s)
            val ch = kotlin.math.cosh(z)
            return a / (4 * s) / (ch * ch)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val s = (xRange / 10).coerceAtLeast(1e-3)
            val a = maxY * 4 * s
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "logistic"
    }

    /**
     * Voigt 简化版 p(x) = a·[η·L(x) + (1-η)·G(x)]
     * L 为 Lorentz，G 为 Gaussian，归一化后混合；η 为混合系数（固定 0.5）
     */
    object Voigt : FitModel {
        override val name = "Voigt a·[η·L+(1-η)·G]"
        override val paramNames = listOf("amplitude", "mu", "sigma", "gamma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]; val g = params[3]
            if (s == 0.0 || g == 0.0) return 0.0
            val gauss = exp(-((x - mu) / s).pow(2) / 2) / (sqrt(2 * PI) * s)
            val lorentz = g / PI / (g * g + (x - mu) * (x - mu))
            return a * 0.5 * (lorentz + gauss)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val s = (xRange / 10).coerceAtLeast(1e-3)
            return doubleArrayOf(maxY * s * sqrt(2 * PI), mu, s, s)
        }
        const val tag = "voigt"
    }

    /** Pseudo-Voigt-1 p(x) = a·[η·L + (1-η)·G]，η 自由参数 */
    object PseudoVoigt1 : FitModel {
        override val name = "Pseudo-Voigt1 a·[η·L+(1-η)·G]"
        override val paramNames = listOf("amplitude", "mu", "sigma", "eta")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]; val eta = params[3]
            if (s == 0.0) return 0.0
            val gauss = exp(-((x - mu) / s).pow(2) / 2) / (sqrt(2 * PI) * s)
            val lorentz = s / PI / (s * s + (x - mu) * (x - mu))
            return a * (eta * lorentz + (1 - eta) * gauss)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val n = min(xs.size, ys.size)
            var maxIdx = 0; var maxY = ys[0]
            for (i in 1 until n) if (ys[i] > maxY) { maxY = ys[i]; maxIdx = i }
            val mu = xs[maxIdx]
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val s = (xRange / 10).coerceAtLeast(1e-3)
            return doubleArrayOf(maxY * s * sqrt(2 * PI), mu, s, 0.5)
        }
        const val tag = "pseudovoigt1"
    }
}

// ===========================================================================
// 增长模型 ← nsl_fit_model_type_growth
// ===========================================================================

object GrowthModels {

    /** 反正切 p(x) = a · atan((x-μ)/s) */
    object Atan : FitModel {
        override val name = "反正切 a·atan((x-μ)/s)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            return a * kotlin.math.atan((x - mu) / s)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = (xs.maxOrNull() ?: 0.0) + (xs.minOrNull() ?: 0.0) / 2
            val s = (xRange / 4).coerceAtLeast(1e-3)
            val a = (ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "atan"
    }

    /** 双曲正切 p(x) = a · tanh((x-μ)/s) */
    object Tanh : FitModel {
        override val name = "双曲正切 a·tanh((x-μ)/s)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            return a * kotlin.math.tanh((x - mu) / s)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = xs.average()
            val s = (xRange / 4).coerceAtLeast(1e-3)
            val a = ((ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)) / 2
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "tanh"
    }

    /** 代数 S 形 p(x) = a · (x-μ)/s / √(1+((x-μ)/s)²) */
    object AlgebraicSigmoid : FitModel {
        override val name = "代数S形 a·(x-μ)/s/√(1+((x-μ)/s)²)"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            val z = (x - mu) / s
            return a * z / sqrt(1 + z * z)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = xs.average()
            val s = (xRange / 4).coerceAtLeast(1e-3)
            val a = ((ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)) / 2
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "alg_sigmoid"
    }

    /** Sigmoid p(x) = a / (1 + exp(-k·(x-μ))) */
    object Sigmoid : FitModel {
        override val name = "Sigmoid a/(1+exp(-k(x-μ)))"
        override val paramNames = listOf("amplitude", "mu", "k")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val k = params[2]
            return a / (1 + exp(-k * (x - mu)))
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = xs.average()
            val k = if (xRange > 0) 4.0 / xRange else 1.0
            val a = (ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)
            return doubleArrayOf(a, mu, k)
        }
        const val tag = "sigmoid"
    }

    /** 误差函数 p(x) = (a/2) · erf((x-μ)/(s√2)) */
    object Erf : FitModel {
        override val name = "误差函数 (a/2)·erf((x-μ)/(s√2))"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            return a / 2 * erf((x - mu) / (s * sqrt(2.0)))
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = xs.average()
            val s = (xRange / 4).coerceAtLeast(1e-3)
            val a = (ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "erf"
    }

    /** Hill 方程 p(x) = a · x^n / (s^n + x^n) */
    object Hill : FitModel {
        override val name = "Hill a·x^n/(s^n+x^n)"
        override val paramNames = listOf("amplitude", "s", "n")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val s = params[1]; val n = params[2]
            if (s == 0.0) return 0.0
            val xn = x.pow(n)
            val sn = s.pow(n)
            return a * xn / (sn + xn)
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val a = ys.maxOrNull() ?: 1.0
            val s = (xs.maxOrNull() ?: 1.0) / 2
            return doubleArrayOf(a, s, 1.0)
        }
        const val tag = "hill"
    }

    /** Gompertz p(x) = a · exp(-b · exp(-c·x)) */
    object Gompertz : FitModel {
        override val name = "Gompertz a·exp(-b·exp(-c·x))"
        override val paramNames = listOf("a", "b", "c")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val b = params[1]; val c = params[2]
            return a * exp(-b * exp(-c * x))
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val a = ys.maxOrNull() ?: 1.0
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val c = if (xRange > 0) 1.0 / xRange else 1.0
            return doubleArrayOf(a, 1.0, c)
        }
        const val tag = "gompertz"
    }

    /** Gudermann 函数 p(x) = a · asin(tanh((x-μ)/s)) */
    object Gudermann : FitModel {
        override val name = "Gudermann a·asin(tanh((x-μ)/s))"
        override val paramNames = listOf("amplitude", "mu", "sigma")
        override fun evaluate(params: DoubleArray, x: Double): Double {
            val a = params[0]; val mu = params[1]; val s = params[2]
            if (s == 0.0) return 0.0
            return a * kotlin.math.asin(kotlin.math.tanh((x - mu) / s))
        }
        override fun initialParams(xs: DoubleArray, ys: DoubleArray): DoubleArray {
            val xRange = (xs.maxOrNull() ?: 1.0) - (xs.minOrNull() ?: 0.0)
            val mu = xs.average()
            val s = (xRange / 4).coerceAtLeast(1e-3)
            val a = ((ys.maxOrNull() ?: 1.0) - (ys.minOrNull() ?: 0.0)) / 2
            return doubleArrayOf(a, mu, s)
        }
        const val tag = "gudermann"
    }
}

// ===========================================================================
// 拟合结果
// ===========================================================================

/**
 * 拟合结果 — 包含参数、统计量、收敛信息。
 * 用于编辑器显示与渲染叠加。
 */
data class FitResult(
    /** 模型名（显示用） */
    val modelName: String,
    /** 参数名（显示用） */
    val paramNames: List<String>,
    /** 拟合参数（顺序同 paramNames） */
    val params: DoubleArray,
    /** 残差 y - predicted */
    val residuals: DoubleArray,
    /** R² (决定系数) */
    val rSquared: Double,
    /** 调整 R² */
    val adjustedRSquared: Double,
    /** 均方根误差 */
    val rmse: Double,
    /** 平均绝对误差 */
    val mae: Double,
    /** Akaike 信息准则 */
    val aic: Double,
    /** Bayesian 信息准则 */
    val bic: Double,
    /** 迭代次数 */
    val iterations: Int,
    /** 是否收敛 */
    val converged: Boolean,
    /** 状态信息（用于显示） */
    val message: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FitResult) return false
        return modelName == other.modelName && paramNames == other.paramNames &&
            params.contentEquals(other.params) && residuals.contentEquals(other.residuals) &&
            rSquared == other.rSquared && rmse == other.rmse && converged == other.converged
    }
    override fun hashCode(): Int {
        var r = modelName.hashCode()
        r = 31 * r + params.contentHashCode()
        r = 31 * r + rSquared.hashCode()
        return r
    }
}

// ===========================================================================
// 内部工具：线性回归（用于初值估计）
// ===========================================================================

/** 线性回归斜率 */
private fun linearSlope(xs: DoubleArray, ys: DoubleArray): Double {
    val n = min(xs.size, ys.size)
    if (n < 2) return 0.0
    val mx = xs.average()
    val my = ys.average()
    var num = 0.0; var den = 0.0
    for (i in 0 until n) {
        num += (xs[i] - mx) * (ys[i] - my)
        den += (xs[i] - mx) * (xs[i] - mx)
    }
    return if (den != 0.0) num / den else 0.0
}

/** 线性回归截距 */
private fun linearIntercept(xs: DoubleArray, ys: DoubleArray): Double {
    val n = min(xs.size, ys.size)
    if (n < 2) return 0.0
    return ys.average() - linearSlope(xs, ys) * xs.average()
}

/**
 * 误差函数 erf 的纯 Kotlin 近似实现（Abramowitz & Stegun 7.1.26）。
 * 最大误差 < 1.5e-7。
 */
private fun erf(x: Double): Double {
    val t = 1.0 / (1.0 + 0.3275911 * abs(x))
    val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
    return if (x >= 0) y else -y
}
