package com.feng.suixinji.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.huawei.hmf.tasks.Task
import com.huawei.hms.mlsdk.MLAnalyzerFactory
import com.huawei.hms.mlsdk.common.MLApplication
import com.huawei.hms.mlsdk.common.MLException
import com.huawei.hms.mlsdk.common.MLFrame
import com.huawei.hms.mlsdk.imgseg.MLImageSegmentation
import com.huawei.hms.mlsdk.imgseg.MLImageSegmentationClassification
import com.huawei.hms.mlsdk.imgseg.MLImageSegmentationSetting
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Local HMS ML Kit multi-class segmentation used by the sticker workflow.
 *
 * The bundled model produces one semantic category byte for each input pixel. This adapter keeps
 * the dominant supported foreground category and returns a transparent ARGB_8888 bitmap. It does
 * not save files or fall back to the original image; those decisions belong to [StickerCutout].
 */
internal object HmsStickerSegmenter {

    const val LOG_TAG = "HmsStickerCutout"

    sealed interface Outcome {
        data class Success(
            val foreground: Bitmap,
            val primaryCategory: Int,
            val categoryCounts: Map<Int, Int>,
            val visibleForegroundPixels: Int,
            val transparentPixels: Int,
            val inferenceDurationMs: Long
        ) : Outcome

        data class Unavailable(val stage: String, val cause: Throwable) : Outcome
        data class NoSupportedForeground(val categoryCounts: Map<Int, Int>) : Outcome
        data class InvalidMask(val expectedLength: Int, val actualLength: Int?) : Outcome
        data class NoBackgroundSeparated(
            val primaryCategory: Int,
            val selectedCoverage: Float,
            val selectedBorderCoverage: Float
        ) : Outcome
        data class Failure(val stage: String, val cause: Throwable) : Outcome
    }

    suspend fun segment(context: Context, input: Bitmap): Outcome = withContext(Dispatchers.Default) {
        if (input.config != Bitmap.Config.ARGB_8888) {
            return@withContext Outcome.Failure(
                stage = "input",
                cause = IllegalArgumentException("HMS segmentation requires ARGB_8888 input")
            )
        }

        Log.i(LOG_TAG, "Input width=${input.width} height=${input.height} config=ARGB_8888")
        val initStartedAt = SystemClock.elapsedRealtime()
        val analyzer = try {
            val setting = MLImageSegmentationSetting.Factory()
                .setExact(true)
                .setAnalyzerType(MLImageSegmentationSetting.IMAGE_SEG)
                .create()
            val application = MLApplication.initialize(context.applicationContext)
            MLAnalyzerFactory.getInstance(application).getImageSegmentationAnalyzer(setting)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.e(
                LOG_TAG,
                "Analyzer initialization failed durationMs=" +
                    "${SystemClock.elapsedRealtime() - initStartedAt} ${errorSummary(error)}",
                error
            )
            return@withContext Outcome.Unavailable("initialization", error)
        }
        Log.i(
            LOG_TAG,
            "Analyzer initialized durationMs=${SystemClock.elapsedRealtime() - initStartedAt} " +
                "analyzerType=IMAGE_SEG exact=true"
        )

        try {
            val inferenceStartedAt = SystemClock.elapsedRealtime()
            val segmentation = try {
                await(analyzer.asyncAnalyseFrame(MLFrame.fromBitmap(input)))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(
                    LOG_TAG,
                    "Inference failed durationMs=" +
                        "${SystemClock.elapsedRealtime() - inferenceStartedAt} ${errorSummary(error)}",
                    error
                )
                return@withContext Outcome.Failure("inference", error)
            }
            val durationMs = SystemClock.elapsedRealtime() - inferenceStartedAt
            val mask = segmentation.masks
            val expectedLength = input.width * input.height
            Log.i(
                LOG_TAG,
                "Inference completed durationMs=$durationMs input=${input.width}x${input.height} " +
                    "maskLength=${mask?.size ?: -1}"
            )
            if (mask == null || mask.size != expectedLength) {
                Log.e(
                    LOG_TAG,
                    "Invalid category mask expectedLength=$expectedLength " +
                        "actualLength=${mask?.size ?: -1}"
                )
                return@withContext Outcome.InvalidMask(expectedLength, mask?.size)
            }

            val counts = IntArray(256)
            val centerCounts = IntArray(256)
            val centerLeft = input.width / 4
            val centerRight = input.width - centerLeft
            val centerTop = input.height / 5
            val centerBottom = input.height - centerTop
            for (index in mask.indices) {
                val category = mask[index].toInt() and 0xff
                counts[category]++
                val x = index % input.width
                val y = index / input.width
                if (x in centerLeft until centerRight && y in centerTop until centerBottom) {
                    centerCounts[category]++
                }
            }
            val categoryCounts = counts.indices
                .filter { counts[it] > 0 }
                .associateWith { counts[it] }
            Log.i(
                LOG_TAG,
                "Unique categories=[${categoryCounts.keys.joinToString { categoryName(it) }}]"
            )
            categoryCounts.forEach { (category, count) ->
                Log.i(LOG_TAG, "Category ${categoryName(category)} pixelCount=$count")
            }

            // Prefer discrete subjects over GRASS. Otherwise a cat on a lawn or a flower with
            // leaves can be replaced by the larger green region. GRASS is used as the primary
            // class only when no person/food/pet/flower class is present.
            val discreteSubjects = discreteSubjectCategories.filter { counts[it] > 0 }
            val primaryCandidates = if (discreteSubjects.isNotEmpty()) {
                discreteSubjects
            } else {
                listOf(MLImageSegmentationClassification.TYPE_GRASS)
                    .filter { counts[it] > 0 }
            }
            val primaryCategory = primaryCandidates
                .maxByOrNull { category ->
                    centerCounts[category].toLong() * CENTER_WEIGHT + counts[category]
                }
                ?: run {
                    Log.w(LOG_TAG, "No supported foreground category in category mask")
                    return@withContext Outcome.NoSupportedForeground(categoryCounts)
                }
            val selectedCategories = buildSet {
                add(primaryCategory)
                // HMS often labels green leaves as GRASS next to a FLOWER subject. Merge that
                // semantic class only when it is not itself most of the image; large lawns stay
                // excluded so a pet/flower sticker does not become a rectangle.
                if (
                    primaryCategory == MLImageSegmentationClassification.TYPE_FLOWER &&
                    counts[MLImageSegmentationClassification.TYPE_GRASS] in
                        1..(expectedLength * MAX_MERGED_GRASS_COVERAGE).toInt()
                ) {
                    add(MLImageSegmentationClassification.TYPE_GRASS)
                }
            }
            Log.i(
                LOG_TAG,
                "Selected categories=[${selectedCategories.joinToString { categoryName(it) }}]"
            )

            val sourcePixels = IntArray(expectedLength)
            input.getPixels(sourcePixels, 0, input.width, 0, 0, input.width, input.height)
            val outputPixels = IntArray(expectedLength)
            val borderSize = (minOf(input.width, input.height) / 20).coerceAtLeast(1)
            var selectedPixels = 0
            var visibleForegroundPixels = 0
            var transparentPixels = 0
            var borderPixels = 0
            var selectedBorderPixels = 0
            for (index in mask.indices) {
                val x = index % input.width
                val y = index / input.width
                val isBorder = x < borderSize || x >= input.width - borderSize ||
                    y < borderSize || y >= input.height - borderSize
                if (isBorder) borderPixels++

                val selected = (mask[index].toInt() and 0xff) in selectedCategories
                if (selected) {
                    selectedPixels++
                    if (isBorder) selectedBorderPixels++
                    val sourcePixel = sourcePixels[index]
                    outputPixels[index] = sourcePixel
                    if (sourcePixel ushr 24 > MIN_VISIBLE_ALPHA) {
                        visibleForegroundPixels++
                    } else {
                        transparentPixels++
                    }
                } else {
                    // Clear RGB as well as alpha so a saved PNG cannot retain hidden background data.
                    outputPixels[index] = 0x00000000
                    transparentPixels++
                }
            }

            val selectedCoverage = selectedPixels.toFloat() / expectedLength
            val selectedBorderCoverage = if (borderPixels == 0) 0f
            else selectedBorderPixels.toFloat() / borderPixels
            Log.i(
                LOG_TAG,
                "Selected category=${categoryName(primaryCategory)} " +
                    "selectedPixels=$selectedPixels visiblePixels=$visibleForegroundPixels " +
                    "transparentPixels=$transparentPixels coverage=$selectedCoverage " +
                    "borderCoverage=$selectedBorderCoverage"
            )

            if (visibleForegroundPixels == 0) {
                Log.w(LOG_TAG, "Selected category produced no visible foreground pixels")
                return@withContext Outcome.NoSupportedForeground(categoryCounts)
            }
            if (
                transparentPixels == 0 ||
                (selectedCoverage >= FULL_FRAME_THRESHOLD &&
                    selectedBorderCoverage >= FULL_FRAME_THRESHOLD)
            ) {
                Log.w(
                    LOG_TAG,
                    "Segmentation did not separate a background; refusing rectangular success"
                )
                return@withContext Outcome.NoBackgroundSeparated(
                    primaryCategory,
                    selectedCoverage,
                    selectedBorderCoverage
                )
            }

            val foreground = Bitmap.createBitmap(
                outputPixels,
                input.width,
                input.height,
                Bitmap.Config.ARGB_8888
            )
            Outcome.Success(
                foreground = foreground,
                primaryCategory = primaryCategory,
                categoryCounts = categoryCounts,
                visibleForegroundPixels = visibleForegroundPixels,
                transparentPixels = transparentPixels,
                inferenceDurationMs = durationMs
            )
        } finally {
            runCatching { analyzer.stop() }
                .onSuccess { Log.i(LOG_TAG, "Analyzer stopped") }
                .onFailure { error ->
                    Log.w(LOG_TAG, "Analyzer stop failed ${errorSummary(error)}", error)
                }
        }
    }

    private suspend fun await(task: Task<MLImageSegmentation>): MLImageSegmentation =
        suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }.addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWith(Result.failure(error))
            }
        }

    private fun errorSummary(error: Throwable): String = if (error is MLException) {
        "type=${error.javaClass.simpleName} errorCode=${error.errCode}"
    } else {
        "type=${error.javaClass.simpleName}"
    }

    internal fun categoryName(category: Int): String = when (category) {
        MLImageSegmentationClassification.TYPE_BACKGOURND -> "TYPE_BACKGOURND($category)"
        MLImageSegmentationClassification.TYPE_HUMAN -> "TYPE_HUMAN($category)"
        MLImageSegmentationClassification.TYPE_SKY -> "TYPE_SKY($category)"
        MLImageSegmentationClassification.TYPE_GRASS -> "TYPE_GRASS($category)"
        MLImageSegmentationClassification.TYPE_FOOD -> "TYPE_FOOD($category)"
        MLImageSegmentationClassification.TYPE_CAT -> "TYPE_CAT($category)"
        MLImageSegmentationClassification.TYPE_BUILD -> "TYPE_BUILD($category)"
        MLImageSegmentationClassification.TYPE_FLOWER -> "TYPE_FLOWER($category)"
        MLImageSegmentationClassification.TYPE_WATER -> "TYPE_WATER($category)"
        MLImageSegmentationClassification.TYPE_SAND -> "TYPE_SAND($category)"
        MLImageSegmentationClassification.TYPE_MOUNTAIN -> "TYPE_MOUNTAIN($category)"
        else -> "UNKNOWN($category)"
    }

    private val discreteSubjectCategories = listOf(
        MLImageSegmentationClassification.TYPE_HUMAN,
        MLImageSegmentationClassification.TYPE_FOOD,
        MLImageSegmentationClassification.TYPE_CAT,
        MLImageSegmentationClassification.TYPE_FLOWER
    )

    private const val CENTER_WEIGHT = 4L
    private const val MIN_VISIBLE_ALPHA = 8
    private const val FULL_FRAME_THRESHOLD = 0.985f
    private const val MAX_MERGED_GRASS_COVERAGE = 0.35f
}
