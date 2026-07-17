package com.feng.suixinji.ui.plot

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 信号处理算法库 — 基于 LabPlot NSL (nsl_dft / nsl_sf_window / nsl_hilbert / nsl_corr / nsl_conv / nsl_filter)
 * 的纯 Kotlin 重写。
 *
 * 算法附录 §3.3 FFT：
 *   - Cooley-Tukey 基 2 迭代算法（输入长度补零到 2 的幂）
 *   - 蝶形运算 + 位反转排序
 *   - 支持正变换（sign=-1）和逆变换（sign=+1）
 *
 * 窗函数 ← nsl_sf_window_type：15 种统一通过 [applyWindow] 施加。
 *
 * Hilbert 变换：通过 FFT 构造解析信号 — 将负频率置零、正频率乘 2，再 IFFT 得虚部。
 *
 * 卷积/相关：直接卷积 O(n·m)，相关通过卷积翻转实现。
 *
 * FFT 滤波 ← nsl_filter_type：
 *   - LowPass / HighPass / BandPass / BandReject
 *   - 理想（矩形）/ 布特沃斯（n 阶衰减）
 */
object PlotSignal {

    // ===========================================================================
    // 窗函数 ← nsl_sf_window_type (nsl_sf_window.h) — 15 种
    // ===========================================================================

    /** 计算窗函数系数 [0..1]，长度为 n */
    fun windowCoefficients(type: WindowType, n: Int): DoubleArray {
        if (n <= 0) return DoubleArray(0)
        if (n == 1) return doubleArrayOf(1.0)
        return when (type) {
            WindowType.Uniform -> DoubleArray(n) { 1.0 }
            WindowType.Triangle -> DoubleArray(n) { i ->
                val mid = (n - 1) / 2.0
                1.0 - kotlin.math.abs(i - mid) / (n / 2.0)
            }
            WindowType.TriangleII -> DoubleArray(n) { i ->
                // Bartlett：两端为 0
                2.0 * i / (n - 1).coerceAtLeast(1)
                val v = 2.0 * i / (n - 1).coerceAtLeast(1)
                if (i <= (n - 1) / 2) v else 2.0 - v
            }
            WindowType.TriangleIII -> DoubleArray(n) { i ->
                // Parzen
                val mid = (n - 1) / 2.0
                val d = kotlin.math.abs(i - mid) / (n / 2.0)
                if (d <= 0.5) 1.0 - 6 * d * d + 6 * d * d * d
                else 2 * (1 - d).let { it * it * it }
            }
            WindowType.Welch -> DoubleArray(n) { i ->
                val mid = (n - 1) / 2.0
                1.0 - ((i - mid) / (n / 2.0)).let { it * it }
            }
            WindowType.Hann -> DoubleArray(n) { i ->
                0.5 * (1 - cos(2 * PI * i / (n - 1)))
            }
            WindowType.Hamming -> DoubleArray(n) { i ->
                0.54 - 0.46 * cos(2 * PI * i / (n - 1))
            }
            WindowType.Blackman -> DoubleArray(n) { i ->
                0.42 - 0.5 * cos(2 * PI * i / (n - 1)) + 0.08 * cos(4 * PI * i / (n - 1))
            }
            WindowType.Nuttall -> DoubleArray(n) { i ->
                0.355768 - 0.487396 * cos(2 * PI * i / (n - 1)) +
                    0.144232 * cos(4 * PI * i / (n - 1)) -
                    0.012604 * cos(6 * PI * i / (n - 1))
            }
            WindowType.BlackmanNuttall -> DoubleArray(n) { i ->
                0.3635819 - 0.4891775 * cos(2 * PI * i / (n - 1)) +
                    0.1365995 * cos(4 * PI * i / (n - 1)) -
                    0.0106411 * cos(6 * PI * i / (n - 1))
            }
            WindowType.BlackmanHarris -> DoubleArray(n) { i ->
                0.35875 - 0.48829 * cos(2 * PI * i / (n - 1)) +
                    0.14128 * cos(4 * PI * i / (n - 1)) -
                    0.01168 * cos(6 * PI * i / (n - 1))
            }
            WindowType.FlatTop -> DoubleArray(n) { i ->
                0.21557895 - 0.41663158 * cos(2 * PI * i / (n - 1)) +
                    0.277263158 * cos(4 * PI * i / (n - 1)) -
                    0.083578947 * cos(6 * PI * i / (n - 1)) +
                    0.006947368 * cos(8 * PI * i / (n - 1))
            }
            WindowType.Cosine -> DoubleArray(n) { i ->
                sin(PI * i / (n - 1))
            }
            WindowType.BartlettHann -> DoubleArray(n) { i ->
                0.62 - 0.48 * kotlin.math.abs(i / (n - 1).toDouble() - 0.5) -
                    0.38 * cos(2 * PI * i / (n - 1))
            }
            WindowType.Lanczos -> DoubleArray(n) { i ->
                val x = 2 * i / (n - 1).toDouble() - 1
                if (x == 0.0) 1.0
                else {
                    val pix = PI * x
                    sin(pix) / pix
                }
            }
        }
    }

    /** 对信号施加窗 */
    fun applyWindow(signal: DoubleArray, type: WindowType): DoubleArray {
        val w = windowCoefficients(type, signal.size)
        return DoubleArray(signal.size) { i -> signal[i] * w[i] }
    }

    // ===========================================================================
    // FFT — Cooley-Tukey 基 2 迭代实现
    // ===========================================================================

    /**
     * 复数 FFT（原地蝶形运算）。
     *
     * @param real 实部数组（长度必须为 2 的幂），会被原地修改
     * @param imag 虚部数组（同长度），会被原地修改
     * @param inverse true=IFFT（除以 n），false=FFT
     */
    fun fftInPlace(real: DoubleArray, imag: DoubleArray, inverse: Boolean = false) {
        val n = real.size
        require(n == imag.size && n > 0) { "实虚部长度必须一致且非空" }
        require(n and (n - 1) == 0) { "长度必须是 2 的幂，实际 $n" }

        // 1. 位反转排序
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                var t = real[i]; real[i] = real[j]; real[j] = t
                t = imag[i]; imag[i] = imag[j]; imag[j] = t
            }
        }

        // 2. 蝶形运算
        val sign = if (inverse) +1.0 else -1.0
        var len = 2
        while (len <= n) {
            val ang = sign * 2 * PI / len
            val wReal = cos(ang)
            val wImag = sin(ang)
            var i = 0
            while (i < n) {
                var curReal = 1.0
                var curImag = 0.0
                val halfLen = len / 2
                for (k in 0 until halfLen) {
                    val idx1 = i + k
                    val idx2 = i + k + halfLen
                    val tReal = curReal * real[idx2] - curImag * imag[idx2]
                    val tImag = curReal * imag[idx2] + curImag * real[idx2]
                    real[idx2] = real[idx1] - tReal
                    imag[idx2] = imag[idx1] - tImag
                    real[idx1] = real[idx1] + tReal
                    imag[idx1] = imag[idx1] + tImag
                    val nextReal = curReal * wReal - curImag * wImag
                    curImag = curReal * wImag + curImag * wReal
                    curReal = nextReal
                }
                i += len
            }
            len = len shl 1
        }

        // 3. IFFT 归一化
        if (inverse) {
            for (i in 0 until n) { real[i] /= n; imag[i] /= n }
        }
    }

    /**
     * 对实信号做 FFT，自动补零到 2 的幂。
     *
     * @return Pair(real, imag) — 频域复数
     */
    fun fftReal(signal: DoubleArray, window: WindowType = WindowType.Uniform): Pair<DoubleArray, DoubleArray> {
        val n = nextPow2(signal.size)
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        val w = windowCoefficients(window, signal.size)
        for (i in signal.indices) real[i] = signal[i] * w[i]
        fftInPlace(real, imag, inverse = false)
        return real to imag
    }

    /**
     * 对复数做 IFFT，返回时域实部/虚部。
     */
    fun ifft(real: DoubleArray, imag: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = real.size
        require(n == imag.size && (n and (n - 1)) == 0)
        val r = real.copyOf()
        val i = imag.copyOf()
        fftInPlace(r, i, inverse = true)
        return r to i
    }

    /** 找 ≥ n 的最小 2 的幂 */
    fun nextPow2(n: Int): Int {
        if (n <= 1) return 1
        var p = 1
        while (p < n) p = p shl 1
        return p
    }

    // ===========================================================================
    // 频谱计算 ← nsl_dft_result_type
    // ===========================================================================

    /**
     * 按 [resultType] 计算频谱。
     *
     * @param real FFT 实部
     * @param imag FFT 虚部
     * @param samplingRate 采样率（Hz），用于计算频率轴
     * @param twoSided true=双侧频谱，false=单侧（折叠负频率到正侧，非 DC/Nyquist 乘 2）
     */
    fun computeSpectrum(
        real: DoubleArray,
        imag: DoubleArray,
        samplingRate: Double,
        resultType: DftResultType,
        twoSided: Boolean,
    ): SpectrumResult {
        val n = real.size
        val freqs = DoubleArray(n) { i -> i * samplingRate / n }
        val values = DoubleArray(n) { i ->
            val re = real[i]; val im = imag[i]
            val mag = sqrt(re * re + im * im)
            when (resultType) {
                DftResultType.Magnitude -> mag
                DftResultType.Amplitude -> {
                    val factor = if (i == 0 || i == n / 2) 1.0 / n else 2.0 / n
                    mag * factor
                }
                DftResultType.Real -> re
                DftResultType.Imag -> im
                DftResultType.Power -> {
                    val factor = if (i == 0 || i == n / 2) 1.0 / n else 2.0 / n
                    (re * re + im * im) * factor
                }
                DftResultType.Phase -> -kotlin.math.atan2(im, re)
                DftResultType.dB -> {
                    val amp = mag / n * (if (i == 0 || i == n / 2) 1.0 else 2.0)
                    20 * log10(amp.coerceAtLeast(1e-12))
                }
                DftResultType.NormdB -> {
                    val amp = mag / n * (if (i == 0 || i == n / 2) 1.0 else 2.0)
                    val db = 20 * log10(amp.coerceAtLeast(1e-12))
                    db  // 归一化在最后统一处理
                }
                DftResultType.SquareMagnitude -> re * re + im * im
                DftResultType.SquareAmplitude -> {
                    val factor = if (i == 0 || i == n / 2) 1.0 / (n * n) else 4.0 / (n * n)
                    (re * re + im * im) * factor
                }
            }
        }
        // 归一化 dB
        val finalValues = if (resultType == DftResultType.NormdB) {
            val maxDb = values.maxOrNull() ?: 0.0
            DoubleArray(n) { i -> values[i] - maxDb }
        } else values

        return if (twoSided) {
            SpectrumResult(freqs = freqs, values = finalValues, n = n, samplingRate = samplingRate)
        } else {
            // 单侧：取 0..n/2
            val half = n / 2 + 1
            SpectrumResult(
                freqs = freqs.copyOfRange(0, half),
                values = finalValues.copyOfRange(0, half),
                n = n,
                samplingRate = samplingRate,
            )
        }
    }

    /** 频谱结果 */
    data class SpectrumResult(
        val freqs: DoubleArray,
        val values: DoubleArray,
        val n: Int,
        val samplingRate: Double,
    )

    // ===========================================================================
    // Hilbert 变换 ← nsl_hilbert — 构造解析信号
    // ===========================================================================

    /**
     * Hilbert 变换：通过 FFT 构造解析信号 z(t) = x(t) + j·h(t)。
     *
     * 算法：
     * 1. 对 x 做 FFT 得 X
     * 2. 构造 H：H[0]=X[0], H[n/2]=X[n/2], H[1..n/2-1]=2·X[i], H[n/2+1..]=0
     * 3. IFFT(H) 的实部即原信号，虚部即 Hilbert 变换
     *
     * @return Pair(原信号, Hilbert 变换) — 长度对齐
     */
    fun hilbert(signal: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = nextPow2(signal.size)
        val real = DoubleArray(n)
        for (i in signal.indices) real[i] = signal[i]
        val imag = DoubleArray(n)
        fftInPlace(real, imag, inverse = false)

        // 构造单边谱
        val hReal = DoubleArray(n)
        val hImag = DoubleArray(n)
        hReal[0] = real[0]; hImag[0] = imag[0]
        if (n % 2 == 0) { hReal[n / 2] = real[n / 2]; hImag[n / 2] = imag[n / 2] }
        for (i in 1 until (n + 1) / 2) {
            hReal[i] = 2 * real[i]; hImag[i] = 2 * imag[i]
        }
        // IFFT
        fftInPlace(hReal, hImag, inverse = true)
        val len = signal.size
        val original = DoubleArray(len) { i -> hReal[i] }
        val hilbertTransformed = DoubleArray(len) { i -> hImag[i] }
        return original to hilbertTransformed
    }

    // ===========================================================================
    // 卷积与相关 ← nsl_conv / nsl_corr
    // ===========================================================================

    /**
     * 线性卷积 x * h，输出长度 len(x)+len(h)-1。
     * 直接法 O(n·m)，适合小信号；大信号可走 FFT，这里从简。
     */
    fun convolve(x: DoubleArray, h: DoubleArray): DoubleArray {
        val n = x.size + h.size - 1
        val result = DoubleArray(n)
        for (i in x.indices) {
            for (j in h.indices) {
                result[i + j] += x[i] * h[j]
            }
        }
        return result
    }

    /**
     * 互相关 r_xy[k] = Σ x[i] · y[i+k]
     * 输出长度 len(x)+len(y)-1，k ∈ [-(len(y)-1), len(x)-1]
     *
     * 实现技巧：r_xy = x * reverse(y)
     */
    fun crossCorrelate(x: DoubleArray, y: DoubleArray): DoubleArray {
        val yReversed = DoubleArray(y.size) { i -> y[y.size - 1 - i] }
        return convolve(x, yReversed)
    }

    /** 自相关 — crossCorrelate(x, x) */
    fun autoCorrelate(x: DoubleArray): DoubleArray = crossCorrelate(x, x)

    // ===========================================================================
    // FFT 滤波 ← nsl_filter_type / nsl_filter_form
    // ===========================================================================

    /**
     * FFT 滤波：在频域施加滤波器，再 IFFT 回时域。
     *
     * @param signal 输入信号
     * @param samplingRate 采样率（Hz）
     * @param filterType 滤波器类型
     * @param filterForm 理想（矩形）或布特沃斯（n 阶衰减）
     * @param order 布特沃斯阶数（理想滤波器忽略）
     * @param cutoff 截止频率（Hz），LowPass/HighPass 用
     * @param bandwidth 带宽（Hz），BandPass/BandReject 的下限；上限 = bandwidth + cutoff
     */
    fun fftFilter(
        signal: DoubleArray,
        samplingRate: Double,
        filterType: FilterType,
        filterForm: FilterForm,
        order: Int,
        cutoff: Double,
        bandwidth: Double,
    ): DoubleArray {
        if (signal.isEmpty()) return signal
        val n = nextPow2(signal.size)
        val real = DoubleArray(n)
        for (i in signal.indices) real[i] = signal[i]
        val imag = DoubleArray(n)
        fftInPlace(real, imag, inverse = false)

        val nyquist = samplingRate / 2
        val fLow = min(cutoff, bandwidth).coerceIn(0.0, nyquist)
        val fHigh = max(cutoff, bandwidth).coerceIn(0.0, nyquist)

        // 构造频域滤波器响应
        for (i in 0 until n) {
            val f = i * samplingRate / n
            val fMirror = if (i > n / 2) (n - i) * samplingRate / n else f  // 折叠到正频率
            val gain = when (filterType) {
                FilterType.LowPass -> filterGain(filterForm, fMirror, fLow, Double.MAX_VALUE, order)
                FilterType.HighPass -> filterGain(filterForm, fMirror, 0.0, fLow, order).let { 1.0 - it }
                FilterType.BandPass -> {
                    val g1 = filterGain(filterForm, fMirror, fHigh, Double.MAX_VALUE, order)
                    val g2 = filterGain(filterForm, fMirror, 0.0, fLow, order).let { 1.0 - it }
                    g1 * g2
                }
                FilterType.BandReject -> {
                    val g1 = filterGain(filterForm, fMirror, fHigh, Double.MAX_VALUE, order)
                    val g2 = filterGain(filterForm, fMirror, 0.0, fLow, order).let { 1.0 - it }
                    1.0 - g1 * g2
                }
            }
            real[i] *= gain
            imag[i] *= gain
        }

        fftInPlace(real, imag, inverse = true)
        return DoubleArray(signal.size) { i -> real[i] }
    }

    /**
     * 计算 [filterForm] 在频率 f 处的通带增益（0..1）。
     * - Ideal: f ∈ [fLow, fHigh) → 1，否则 0
     * - Butterworth: |H(f)| = 1 / √(1 + (f/fc)^(2n))
     */
    private fun filterGain(
        form: FilterForm,
        f: Double,
        fLow: Double,
        fHigh: Double,
        order: Int,
    ): Double {
        return when (form) {
            FilterForm.Ideal -> if (f in fLow..fHigh) 1.0 else 0.0
            FilterForm.Butterworth -> {
                val fc = if (fHigh == Double.MAX_VALUE) fLow else (fLow + fHigh) / 2
                if (fc <= 0) 0.0 else {
                    val ratio = f / fc
                    1.0 / sqrt(1.0 + ratio.pow(2.0 * order.coerceAtLeast(1)))
                }
            }
            // M4 简化：其他滤波器形式退化为 Butterworth 近似
            FilterForm.ChebyshevI,
            FilterForm.ChebyshevII,
            FilterForm.Legendre,
            FilterForm.Bessel -> {
                val fc = if (fHigh == Double.MAX_VALUE) fLow else (fLow + fHigh) / 2
                if (fc <= 0) 0.0 else {
                    val ratio = f / fc
                    1.0 / sqrt(1.0 + ratio.pow(2.0 * order.coerceAtLeast(1)))
                }
            }
        }
    }
}

// ===========================================================================
// 信号处理输出（用于渲染）
// ===========================================================================

/** 信号分析输出 — 频谱或时域曲线 */
sealed interface SignalOutput {
    /** 频谱图（频率-幅值） */
    data class Spectrum(
        val freqs: DoubleArray,
        val values: DoubleArray,
        val label: String,
    ) : SignalOutput

    /** 时域曲线（如 Hilbert 虚部、自相关） */
    data class TimeSeries(
        val xs: DoubleArray,
        val ys: DoubleArray,
        val label: String,
    ) : SignalOutput
}
