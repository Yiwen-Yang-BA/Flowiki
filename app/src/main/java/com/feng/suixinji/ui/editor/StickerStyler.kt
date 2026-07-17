package com.feng.suixinji.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.opengl.GLES20
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.opengles.GL10
import jp.co.cyberagent.android.gpuimage.GPUImageRenderer
import jp.co.cyberagent.android.gpuimage.filter.GPUImageFilter
import jp.co.cyberagent.android.gpuimage.filter.GPUImageFilterGroup
import jp.co.cyberagent.android.gpuimage.filter.GPUImageGaussianBlurFilter
import jp.co.cyberagent.android.gpuimage.filter.GPUImagePixelationFilter
import jp.co.cyberagent.android.gpuimage.filter.GPUImageSketchFilter
import jp.co.cyberagent.android.gpuimage.filter.GPUImageToonFilter

/**
 * DIY 贴纸风格化：漫画 / 像素 / 素描，基于 GPUImage 的成熟着色器实现。
 * 始终从原始抠图文件出发生成（文件名约定 `<base>-style-<风格>.png`），
 * 反复切换不会叠加劣化；每种风格结果落盘缓存，重复应用直接复用。
 * 滤镜只作用于 RGB，输出后回贴原始 alpha——羽化边缘与主体轮廓完整保留。
 */
object StickerStyler {

    /** style: original | comic | pixel | sketch。返回目标文件路径，失败返回 null。 */
    fun stylize(context: Context, currentPath: String, style: String): String? = runCatching {
        val current = File(currentPath)
        val baseName = current.nameWithoutExtension.substringBefore("-style")
        val baseFile = File(current.parentFile, "$baseName.png")
        val source = if (baseFile.exists()) baseFile else current
        if (style == "original") return@runCatching source.absolutePath
        // 命名带算法版本号：换滤镜实现后旧缓存自动失效
        val output = File(source.parentFile, "$baseName-style3-$style.png")
        if (output.exists()) return@runCatching output.absolutePath
        val bitmap = BitmapFactory.decodeFile(source.absolutePath) ?: return@runCatching null
        val styled = applyFilter(bitmap, style) ?: return@runCatching null
        output.outputStream().use { styled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        output.absolutePath
    }.onFailure {
        android.util.Log.w("StickerStyler", "风格化失败: $style", it)
    }.getOrNull()

    private fun filterFor(source: Bitmap, style: String): GPUImageFilter? = when (style) {
        // 卡通：先高斯模糊压掉高光噪点（否则 Sobel 边缘检测会在亮部产生大量黑点），
        // 再做色阶量化 + 边缘描线；阈值调高进一步过滤弱边缘
        "comic" -> GPUImageFilterGroup(
            listOf(
                GPUImageGaussianBlurFilter(1.5f),
                GPUImageToonFilter().apply {
                    setThreshold(0.65f)
                    setQuantizationLevels(8f)
                }
            )
        )
        // 马赛克像素化（alpha 由原图回贴，轮廓仍然清晰可辨）
        "pixel" -> GPUImagePixelationFilter().apply {
            setPixel((maxOf(source.width, source.height) / 72f).coerceAtLeast(4f))
        }
        // 铅笔素描着色器
        "sketch" -> GPUImageSketchFilter()
        else -> null
    }

    private fun applyFilter(source: Bitmap, style: String): Bitmap? {
        val filter = filterFor(source, style) ?: return null
        // 透明区域先铺白，避免着色器读取到无效 RGB 产生脏边
        val flattened = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(flattened).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, null)
        }
        val filtered = renderOffscreen(flattened, filter) ?: return null
        // 回贴原始 alpha：逐像素移植（Skia DST_IN 遮罩在此路径上实测不生效，
        // 输出全不透明的“白底照片”；直接搬运 alpha 通道最可靠）
        val width = source.width
        val height = source.height
        val styledPixels = IntArray(width * height)
        filtered.getPixels(styledPixels, 0, width, 0, 0, width, height)
        val basePixels = IntArray(width * height)
        source.getPixels(basePixels, 0, width, 0, 0, width, height)
        for (i in styledPixels.indices) {
            styledPixels[i] = (basePixels[i] and 0xFF000000.toInt()) or (styledPixels[i] and 0x00FFFFFF)
        }
        return Bitmap.createBitmap(styledPixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * 自建 EGL 离屏渲染 + 纯 Kotlin glReadPixels 读回。
     * 刻意不用 GPUImage 的 PixelBuffer：它的像素读回依赖未做 16KB 对齐的
     * libyuv-decoder.so——打包它会触发系统兼容性警告弹窗，剔除它则直接
     * UnsatisfiedLinkError。绕开后该 so 可以安全地从 APK 中剔除。
     */
    private fun renderOffscreen(source: Bitmap, filter: GPUImageFilter): Bitmap? {
        val width = source.width
        val height = source.height
        val egl = EGLContext.getEGL() as EGL10
        val display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
        if (!egl.eglInitialize(display, IntArray(2))) return null
        val configs = arrayOfNulls<EGLConfig>(1)
        val configCount = IntArray(1)
        egl.eglChooseConfig(
            display,
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                EGL10.EGL_NONE
            ),
            configs, 1, configCount
        )
        if (configCount[0] == 0) return null
        val config = configs[0]
        val eglContext = egl.eglCreateContext(
            display, config, EGL10.EGL_NO_CONTEXT,
            intArrayOf(0x3098, 2, EGL10.EGL_NONE) // EGL_CONTEXT_CLIENT_VERSION = 2
        )
        if (eglContext == EGL10.EGL_NO_CONTEXT) return null
        val surface = egl.eglCreatePbufferSurface(
            display, config,
            intArrayOf(EGL10.EGL_WIDTH, width, EGL10.EGL_HEIGHT, height, EGL10.EGL_NONE)
        )
        if (surface == EGL10.EGL_NO_SURFACE) {
            egl.eglDestroyContext(display, eglContext)
            return null
        }
        return try {
            egl.eglMakeCurrent(display, surface, surface, eglContext)
            val gl = eglContext.gl as GL10
            val renderer = GPUImageRenderer(filter)
            renderer.onSurfaceCreated(gl, config)
            renderer.onSurfaceChanged(gl, width, height)
            renderer.setImageBitmap(source, false)
            // 第一帧执行入队的纹理加载与滤镜初始化，第二帧真正出图
            renderer.onDrawFrame(gl)
            renderer.onDrawFrame(gl)
            val bytes = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes)
            // RGBA → ARGB，并垂直翻转（GL 原点在左下角）
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val sourceRow = y * width * 4
                val targetRow = (height - 1 - y) * width
                for (x in 0 until width) {
                    val i = sourceRow + x * 4
                    val r = bytes.get(i).toInt() and 0xFF
                    val g = bytes.get(i + 1).toInt() and 0xFF
                    val b = bytes.get(i + 2).toInt() and 0xFF
                    val a = bytes.get(i + 3).toInt() and 0xFF
                    pixels[targetRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        } finally {
            egl.eglMakeCurrent(
                display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT
            )
            egl.eglDestroySurface(display, surface)
            egl.eglDestroyContext(display, eglContext)
        }
    }
}
