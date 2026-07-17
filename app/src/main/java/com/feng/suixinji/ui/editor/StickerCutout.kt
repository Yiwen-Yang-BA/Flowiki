package com.feng.suixinji.ui.editor

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * DIY 贴纸抠图：用 ML Kit Subject Segmentation 把照片主体抠出为带透明通道的
 * 贴纸位图。模型经 Play services 下发，设备不支持时调用方回退为原图贴纸。
 */
object StickerCutout {

    private const val MAX_INPUT_SIZE = 1280

    /** 抠出主体、加白描边后保存为 PNG，返回文件绝对路径；失败返回 failure。 */
    suspend fun cutout(context: Context, source: Bitmap): Result<String> = runCatching {
        val input = ensureSoftware(downscale(source))
        val foreground = ensureSoftware(
            segment(input) ?: error("分割结果为空")
        )
        val outlined = withOutline(featherAlpha(trimTransparent(foreground)))
        saveSticker(context, outlined)
    }.onFailure {
        // 失败会静默回退为原图，这里必须留痕，否则“为什么没抠图”无从排查
        android.util.Log.w("StickerCutout", "主体分割失败，回退原图贴纸", it)
    }

    /** getPixels/extractAlpha 不支持 HARDWARE 位图，统一转成软件 ARGB_8888。 */
    private fun ensureSoftware(bitmap: Bitmap): Bitmap =
        if (bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else bitmap

    /** 抠图不可用时的回退：直接把原图保存为贴纸素材。 */
    fun saveOriginal(context: Context, source: Bitmap): String =
        saveSticker(context, downscale(source))

    /**
     * 预热：用一张小图触发 Play services 分割模块的下载与初始化。
     * 模块首次下发需要数秒，不预热的话用户第一次抠图必然回退原图。
     */
    suspend fun warmUp() {
        runCatching {
            segment(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888))
        }.onFailure {
            android.util.Log.i("StickerCutout", "分割模块预热未完成（可能正在下载）", it)
        }
    }

    /**
     * 裁掉四周的全透明留白：分割输出与原图同尺寸，主体往往只占一小块，
     * 直接使用会让贴纸的有效分辨率骤降（显示时被整体放大 → 模糊）。
     */
    private fun trimTransparent(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        var left = width; var top = height; var right = -1; var bottom = -1
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                if (pixels[rowOffset + x] ushr 24 > 8) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return source
        val pad = (maxOf(right - left, bottom - top) * 0.02f).toInt().coerceAtLeast(2)
        val cropLeft = (left - pad).coerceAtLeast(0)
        val cropTop = (top - pad).coerceAtLeast(0)
        val cropWidth = (right + pad).coerceAtMost(width - 1) - cropLeft + 1
        val cropHeight = (bottom + pad).coerceAtMost(height - 1) - cropTop + 1
        return Bitmap.createBitmap(source, cropLeft, cropTop, cropWidth, cropHeight)
    }

    /**
     * 羽化主体 alpha 边缘：分割掩膜接近二值硬边，直接显示会有明显阶梯锯齿。
     * 用模糊后的自身剪影做 DST_IN 掩膜，让边缘获得 2~5px 的平滑透明过渡。
     */
    private fun featherAlpha(source: Bitmap): Bitmap {
        val radius = (maxOf(source.width, source.height) * 0.004f).coerceIn(2f, 5f)
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(result)
        canvas.drawBitmap(source, 0f, 0f, null)
        val alpha = source.extractAlpha()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = android.graphics.BlurMaskFilter(
                radius, android.graphics.BlurMaskFilter.Blur.NORMAL
            )
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(alpha, 0f, 0f, paint)
        alpha.recycle()
        return result
    }

    /**
     * 贴纸式白描边：把主体轮廓向外扩出一圈实心白边并轻微羽化。
     * 白边视觉上盖住分割边缘的锯齿，也让贴纸更有“贴纸感”。
     */
    private fun withOutline(source: Bitmap): Bitmap {
        val stroke = (maxOf(source.width, source.height) * 0.022f).coerceIn(5f, 16f)
        val pad = (stroke * 1.8f).toInt() + 2
        val result = Bitmap.createBitmap(
            source.width + pad * 2, source.height + pad * 2, Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(result)
        val alpha = source.extractAlpha()
        val outlinePaint = android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
        ).apply {
            color = android.graphics.Color.WHITE
            // 轻微羽化描边外缘，弱化残余锯齿
            maskFilter = android.graphics.BlurMaskFilter(
                (stroke * 0.35f).coerceAtLeast(1.5f),
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
        }
        // 沿 16 个方向偏移绘制 alpha 剪影，叠出一圈实心白色描边
        val directions = 16
        for (index in 0 until directions) {
            val angle = 2.0 * Math.PI * index / directions
            canvas.drawBitmap(
                alpha,
                pad + (Math.cos(angle) * stroke).toFloat(),
                pad + (Math.sin(angle) * stroke).toFloat(),
                outlinePaint
            )
        }
        alpha.recycle()
        canvas.drawBitmap(
            source, pad.toFloat(), pad.toFloat(),
            android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
            )
        )
        return result
    }

    private suspend fun segment(bitmap: Bitmap): Bitmap? =
        suspendCancellableCoroutine { continuation ->
            val segmenter = SubjectSegmentation.getClient(
                SubjectSegmenterOptions.Builder()
                    .enableForegroundBitmap()
                    .build()
            )
            segmenter.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result.foregroundBitmap)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                }
                .addOnCompleteListener { segmenter.close() }
        }

    private fun downscale(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= MAX_INPUT_SIZE) return source
        val ratio = MAX_INPUT_SIZE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun saveSticker(context: Context, bitmap: Bitmap): String {
        val directory = File(context.filesDir, "diy_stickers").apply { mkdirs() }
        val file = File(directory, "diy-${System.currentTimeMillis()}.png")
        file.outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        return file.absolutePath
    }
}
