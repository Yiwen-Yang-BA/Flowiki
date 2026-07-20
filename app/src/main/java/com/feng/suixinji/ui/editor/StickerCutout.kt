package com.feng.suixinji.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Builds a transparent DIY sticker with Google ML Kit or the bundled HMS ML Kit model. */
object StickerCutout {

    private const val LOG_TAG = "StickerCutout"
    private const val MAX_INPUT_SIZE = 1280

    enum class Engine {
        GOOGLE_ML_KIT,
        HMS_ML_KIT
    }

    data class Output(val path: String, val engine: Engine)

    /**
     * Tries Google only when Google Play services is usable. If Google is unavailable or its
     * segmentation fails, the exact same ARGB_8888 bitmap is passed to HMS multi-class IMAGE_SEG.
     * A failed segmentation never masquerades as success; the caller owns the explicit original
     * image fallback.
     */
    suspend fun cutout(context: Context, source: Bitmap): Result<Output> {
        val input = try {
            ensureSoftware(downscale(source))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            return Result.failure(error)
        }

        var googleFailure: Throwable? = null
        if (isGoogleSegmentationUsable(context)) {
            Log.i(LOG_TAG, "Trying Google subject segmentation input=${input.width}x${input.height}")
            val googleForeground = try {
                googleSegment(input)?.let(::ensureSoftware)
                    ?: error("Google subject segmentation returned no foreground bitmap")
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                googleFailure = error
                Log.w(
                    LOG_TAG,
                    "Google segmentation failed; trying HMS type=${error.javaClass.simpleName}",
                    error
                )
                null
            }
            if (googleForeground != null) {
                val googleOutput = finalizeForeground(context, googleForeground)
                    .map { path -> Output(path, Engine.GOOGLE_ML_KIT) }
                    .onSuccess { Log.i(LOG_TAG, "Sticker cutout succeeded engine=GOOGLE_ML_KIT") }
                if (googleOutput.isSuccess) return googleOutput
                googleFailure = googleOutput.exceptionOrNull()
                Log.w(
                    LOG_TAG,
                    "Google foreground was unusable; trying HMS type=" +
                        googleFailure?.javaClass?.simpleName,
                    googleFailure
                )
            }
        } else {
            Log.i(LOG_TAG, "Google segmentation skipped: Google Play services unavailable")
        }

        Log.i(LOG_TAG, "Trying HMS IMAGE_SEG input=${input.width}x${input.height}")
        val hmsOutcome = try {
            HmsStickerSegmenter.segment(context, input)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            HmsStickerSegmenter.Outcome.Failure("adapter", error)
        }
        if (hmsOutcome is HmsStickerSegmenter.Outcome.Success) {
            return finalizeForeground(context, hmsOutcome.foreground)
                .map { path -> Output(path, Engine.HMS_ML_KIT) }
                .onSuccess {
                    Log.i(
                        LOG_TAG,
                        "Sticker cutout succeeded engine=HMS_ML_KIT " +
                            "category=${HmsStickerSegmenter.categoryName(hmsOutcome.primaryCategory)}"
                    )
                }
        }

        val hmsFailure = hmsFailure(hmsOutcome)
        googleFailure?.let(hmsFailure::addSuppressed)
        Log.w(
            LOG_TAG,
            "All segmentation engines failed; caller may explicitly use original image " +
                "hmsOutcome=${hmsOutcome.javaClass.simpleName}",
            hmsFailure
        )
        return Result.failure(hmsFailure)
    }

    /** Saves the original bitmap only when the UI has explicitly decided to fall back. */
    fun saveOriginal(context: Context, source: Bitmap): Result<String> = runCatching {
        saveSticker(context, downscale(source))
    }.onFailure { error ->
        Log.e(LOG_TAG, "Original-image fallback could not be saved", error)
    }

    /** Avoid touching Google's optional module on devices without usable Google Play services. */
    suspend fun warmUp(context: Context) {
        if (!isGoogleSegmentationUsable(context)) {
            Log.i(LOG_TAG, "Google segmentation warm-up skipped: Google Play services unavailable")
            return
        }
        try {
            googleSegment(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.i(
                LOG_TAG,
                "Google segmentation warm-up incomplete type=${error.javaClass.simpleName}",
                error
            )
        }
    }

    private fun isGoogleSegmentationUsable(context: Context): Boolean = runCatching {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
            ConnectionResult.SUCCESS
    }.getOrDefault(false)

    private suspend fun finalizeForeground(context: Context, foreground: Bitmap): Result<String> {
        return try {
            requireUsefulForeground(foreground)
            val outlined = withContext(Dispatchers.Default) {
                withOutline(featherAlpha(trimTransparent(foreground)))
            }
            val path = withContext(Dispatchers.IO) { saveSticker(context, outlined) }
            Result.success(path)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.e(LOG_TAG, "Foreground post-processing failed", error)
            Result.failure(error)
        }
    }

    private fun requireUsefulForeground(source: Bitmap) {
        val pixels = IntArray(source.width * source.height)
        source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
        val visible = pixels.count { it ushr 24 > 8 }
        require(visible > 0) { "Foreground is fully transparent" }
        require(visible < pixels.size) { "Foreground contains no transparent background" }
    }

    /** getPixels/extractAlpha do not support hardware bitmaps. */
    private fun ensureSoftware(bitmap: Bitmap): Bitmap =
        if (bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: error("Unable to convert bitmap to ARGB_8888")
        } else {
            bitmap
        }

    private fun trimTransparent(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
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
        require(right >= left && bottom >= top) { "Foreground has no visible bounds" }
        val pad = (maxOf(right - left, bottom - top) * 0.02f).toInt().coerceAtLeast(2)
        val cropLeft = (left - pad).coerceAtLeast(0)
        val cropTop = (top - pad).coerceAtLeast(0)
        val cropWidth = (right + pad).coerceAtMost(width - 1) - cropLeft + 1
        val cropHeight = (bottom + pad).coerceAtMost(height - 1) - cropTop + 1
        return Bitmap.createBitmap(source, cropLeft, cropTop, cropWidth, cropHeight)
    }

    private fun featherAlpha(source: Bitmap): Bitmap {
        val radius = (maxOf(source.width, source.height) * 0.004f).coerceIn(2f, 5f)
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(result)
        canvas.drawBitmap(source, 0f, 0f, null)
        val alpha = source.extractAlpha()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = android.graphics.BlurMaskFilter(
                radius,
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        }
        canvas.drawBitmap(alpha, 0f, 0f, paint)
        alpha.recycle()
        return result
    }

    private fun withOutline(source: Bitmap): Bitmap {
        val stroke = (maxOf(source.width, source.height) * 0.022f).coerceIn(5f, 16f)
        val pad = (stroke * 1.8f).toInt() + 2
        val result = Bitmap.createBitmap(
            source.width + pad * 2,
            source.height + pad * 2,
            Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(result)
        val alpha = source.extractAlpha()
        val outlinePaint = android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
        ).apply {
            color = android.graphics.Color.WHITE
            maskFilter = android.graphics.BlurMaskFilter(
                (stroke * 0.35f).coerceAtLeast(1.5f),
                android.graphics.BlurMaskFilter.Blur.NORMAL
            )
        }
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
            source,
            pad.toFloat(),
            pad.toFloat(),
            android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG
            )
        )
        return result
    }

    private suspend fun googleSegment(bitmap: Bitmap): Bitmap? =
        suspendCancellableCoroutine { continuation ->
            val segmenter = SubjectSegmentation.getClient(
                SubjectSegmenterOptions.Builder()
                    .enableForegroundBitmap()
                    .build()
            )
            val closed = AtomicBoolean(false)
            fun closeOnce() {
                if (closed.compareAndSet(false, true)) segmenter.close()
            }
            continuation.invokeOnCancellation { closeOnce() }
            segmenter.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result.foregroundBitmap)
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                }
                .addOnCompleteListener { closeOnce() }
        }

    private fun hmsFailure(outcome: HmsStickerSegmenter.Outcome): Throwable = when (outcome) {
        is HmsStickerSegmenter.Outcome.Success ->
            IllegalStateException("Unexpected HMS success handling state")
        is HmsStickerSegmenter.Outcome.Unavailable ->
            IllegalStateException("HMS unavailable at ${outcome.stage}", outcome.cause)
        is HmsStickerSegmenter.Outcome.NoSupportedForeground ->
            IllegalStateException("HMS found no supported foreground category")
        is HmsStickerSegmenter.Outcome.InvalidMask ->
            IllegalStateException(
                "HMS returned an invalid mask: expected=${outcome.expectedLength} " +
                    "actual=${outcome.actualLength}"
            )
        is HmsStickerSegmenter.Outcome.NoBackgroundSeparated ->
            IllegalStateException(
                "HMS mask did not separate background: category=" +
                    HmsStickerSegmenter.categoryName(outcome.primaryCategory)
            )
        is HmsStickerSegmenter.Outcome.Failure ->
            IllegalStateException("HMS failed at ${outcome.stage}", outcome.cause)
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
        check(directory.isDirectory) { "Unable to create DIY sticker directory" }
        val file = File(directory, "diy-${UUID.randomUUID()}.png")
        file.outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                "Unable to encode DIY sticker PNG"
            }
        }
        return file.absolutePath
    }
}
