package com.feng.suixinji.ink

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

data class InkSample(val x: Float, val y: Float, val timestampMillis: Long)

object DeviceInkRecognizer {
    suspend fun recognize(
        strokes: List<List<InkSample>>,
        writingAreaWidth: Float? = null,
        writingAreaHeight: Float? = null,
        preContext: String = "",
        languageTag: String = "zh-Hani-CN",
        enableSymbolGeometry: Boolean = false
    ): Result<String> = runCatching {
        val identifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag(languageTag)
            ?: error("设备不支持 $languageTag 手写识别模型")
        val model = DigitalInkRecognitionModel.builder(identifier).build()

        suspendCancellableCoroutine { continuation ->
            RemoteModelManager.getInstance()
                .download(model, DownloadConditions.Builder().build())
                .addOnSuccessListener { continuation.resume(Unit) }
                .addOnFailureListener { continuation.resume(Unit) }
        }

        val inkBuilder = Ink.builder()
        strokes.forEach { samples ->
            val strokeBuilder = Ink.Stroke.builder()
            samples.forEach { sample ->
                strokeBuilder.addPoint(Ink.Point.create(sample.x, sample.y, sample.timestampMillis))
            }
            inkBuilder.addStroke(strokeBuilder.build())
        }

        val recognizer = DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(model).build()
        )
        try {
            suspendCancellableCoroutine { continuation ->
                val ink = inkBuilder.build()
                val recognitionTask = if (
                    writingAreaWidth != null && writingAreaWidth > 0f &&
                    writingAreaHeight != null && writingAreaHeight > 0f
                ) {
                    val context = RecognitionContext.builder()
                        .setPreContext(preContext.takeLast(20))
                        .setWritingArea(WritingArea(writingAreaWidth, writingAreaHeight))
                        .build()
                    recognizer.recognize(ink, context)
                } else {
                    recognizer.recognize(ink)
                }
                recognitionTask
                    .addOnSuccessListener { result ->
                        val candidates = result.candidates.take(5).map { it.text }
                        val first = candidates.firstOrNull().orEmpty()
                        val firstCore = first.filterNot(::isPunctuation)
                        val slashLikeStroke = if (enableSymbolGeometry) writingAreaHeight?.let { areaHeight ->
                            strokes.any(::isSlashLikeStroke) &&
                                strokes.maxOfOrNull { samples ->
                                    if (samples.isEmpty()) 0f
                                    else samples.maxOf { it.y } - samples.minOf { it.y }
                                }?.let { it / areaHeight >= .12f } == true
                        } == true else false
                        val punctuationAware = candidates
                            .filter { candidate -> candidate.filterNot(::isPunctuation) == firstCore }
                            .filter { candidate -> punctuationCount(candidate) <= punctuationCount(first) + 3 }
                            .maxByOrNull { candidate ->
                                punctuationCount(candidate) * 2 +
                                    if (slashLikeStroke && candidate.any { it in "/\\／＼" }) 3 else 0
                            }
                        val inferredSlashes = writingAreaHeight
                            ?.takeIf { enableSymbolGeometry }
                            ?.let { detectStandaloneSlashes(strokes, it) }
                            .orEmpty()
                        val recognized = punctuationAware ?: first
                        continuation.resume(
                            buildString {
                                append(recognized)
                                if (
                                    enableSymbolGeometry && writingAreaHeight != null &&
                                    detectStandaloneComma(strokes, writingAreaHeight) &&
                                    recognized.none { it in "，,、､،" }
                                ) {
                                    append('，')
                                }
                                if (
                                    enableSymbolGeometry && writingAreaHeight != null &&
                                    detectSemicolon(strokes, writingAreaHeight) &&
                                    recognized.none { it in "；;" }
                                ) {
                                    append('；')
                                }
                                inferredSlashes.forEach { slash ->
                                    if (slash !in recognized) append(slash)
                                }
                            }
                        )
                    }
                    .addOnFailureListener { continuation.resume("") }
            }.ifBlank { error("未识别到文字") }
        } finally {
            recognizer.close()
        }
    }

    private fun punctuationCount(text: String): Int = text.count(::isPunctuation)

    private fun isSlashLikeStroke(samples: List<InkSample>): Boolean {
        if (samples.size < 2) return false
        val dx = samples.last().x - samples.first().x
        val dy = samples.last().y - samples.first().y
        val endpointDistance = kotlin.math.sqrt(dx * dx + dy * dy)
        val pathLength = samples.zipWithNext().sumOf { (from, to) ->
            val segmentX = to.x - from.x
            val segmentY = to.y - from.y
            kotlin.math.sqrt(segmentX * segmentX + segmentY * segmentY).toDouble()
        }.toFloat()
        val slopeRatio = kotlin.math.abs(dx) / kotlin.math.abs(dy).coerceAtLeast(1f)
        return pathLength > 8f && endpointDistance / pathLength.coerceAtLeast(1f) > .82f &&
            kotlin.math.abs(dy) > 8f && slopeRatio in .25f..4f
    }

    private fun detectStandaloneSlashes(
        strokes: List<List<InkSample>>,
        writingAreaHeight: Float
    ): Set<Char> {
        val proximity = (writingAreaHeight * .04f).coerceIn(5f, 12f)
        return buildSet {
            strokes.forEachIndexed { index, samples ->
                if (!isSlashLikeStroke(samples) || samples.isEmpty()) return@forEachIndexed
                val height = samples.maxOf { it.y } - samples.minOf { it.y }
                if (height / writingAreaHeight < .12f) return@forEachIndexed
                val left = samples.minOf { it.x }
                val top = samples.minOf { it.y }
                val right = samples.maxOf { it.x }
                val bottom = samples.maxOf { it.y }
                val touchesAnotherStroke = strokes.indices.any { otherIndex ->
                    if (otherIndex == index || strokes[otherIndex].isEmpty()) return@any false
                    val other = strokes[otherIndex]
                    val otherLeft = other.minOf { it.x }
                    val otherTop = other.minOf { it.y }
                    val otherRight = other.maxOf { it.x }
                    val otherBottom = other.maxOf { it.y }
                    val boxesTouch = left - proximity <= otherRight && right + proximity >= otherLeft &&
                        top - proximity <= otherBottom && bottom + proximity >= otherTop
                    if (!boxesTouch) return@any false
                    if (isSlashLikeStroke(other)) {
                        val centerX = (left + right) / 2f
                        val centerY = (top + bottom) / 2f
                        val otherCenterX = (otherLeft + otherRight) / 2f
                        val otherCenterY = (otherTop + otherBottom) / 2f
                        val centerDistance = kotlin.math.sqrt(
                            (centerX - otherCenterX) * (centerX - otherCenterX) +
                                (centerY - otherCenterY) * (centerY - otherCenterY)
                        )
                        // Same-center diagonals form ×; adjacent diagonals form /\ and remain separate.
                        centerDistance <= proximity
                    } else true
                }
                if (!touchesAnotherStroke) {
                    val dx = samples.last().x - samples.first().x
                    val dy = samples.last().y - samples.first().y
                    add(if (dx * dy < 0f) '/' else '\\')
                }
            }
        }
    }

    private fun detectStandaloneComma(
        strokes: List<List<InkSample>>,
        writingAreaHeight: Float
    ): Boolean {
        val proximity = (writingAreaHeight * .035f).coerceIn(4f, 10f)
        return strokes.indices.any { index ->
            val samples = strokes[index]
            if (!isCommaHook(samples, writingAreaHeight)) return@any false

            val left = samples.minOf { it.x }
            val top = samples.minOf { it.y }
            val right = samples.maxOf { it.x }
            val bottom = samples.maxOf { it.y }
            val isolated = strokes.indices.none { otherIndex ->
                if (otherIndex == index || strokes[otherIndex].isEmpty()) return@none false
                val other = strokes[otherIndex]
                left - proximity <= other.maxOf { it.x } &&
                    right + proximity >= other.minOf { it.x } &&
                    top - proximity <= other.maxOf { it.y } &&
                    bottom + proximity >= other.minOf { it.y }
            }
            isolated
        }
    }

    private fun detectSemicolon(
        strokes: List<List<InkSample>>,
        writingAreaHeight: Float
    ): Boolean {
        val hooks = strokes.filter { isCommaHook(it, writingAreaHeight) }
        val dots = strokes.filter { isDotStroke(it, writingAreaHeight) }
        return hooks.any { hook ->
            val hookCenterX = (hook.minOf { it.x } + hook.maxOf { it.x }) / 2f
            val hookTop = hook.minOf { it.y }
            dots.any { dot ->
                if (dot === hook) return@any false
                val dotCenterX = (dot.minOf { it.x } + dot.maxOf { it.x }) / 2f
                val dotCenterY = (dot.minOf { it.y } + dot.maxOf { it.y }) / 2f
                dotCenterY < hookTop &&
                    hookTop - dotCenterY < writingAreaHeight * .24f &&
                    kotlin.math.abs(dotCenterX - hookCenterX) < writingAreaHeight * .09f
            }
        }
    }

    private fun isCommaHook(samples: List<InkSample>, writingAreaHeight: Float): Boolean {
        if (samples.size < 2) return false
        val width = samples.maxOf { it.x } - samples.minOf { it.x }
        val height = samples.maxOf { it.y } - samples.minOf { it.y }
        val pathLength = samples.zipWithNext().sumOf { (from, to) ->
            val dx = to.x - from.x
            val dy = to.y - from.y
            kotlin.math.sqrt(dx * dx + dy * dy).toDouble()
        }.toFloat()
        val endpointDx = samples.last().x - samples.first().x
        val endpointDy = samples.last().y - samples.first().y
        val endpointDistance = kotlin.math.sqrt(endpointDx * endpointDx + endpointDy * endpointDy)
        return height / writingAreaHeight in 0.035f..0.18f &&
            pathLength / writingAreaHeight in 0.04f..0.30f &&
            width > 2f &&
            endpointDistance / pathLength.coerceAtLeast(1f) in 0.15f..0.99f
    }

    private fun isDotStroke(samples: List<InkSample>, writingAreaHeight: Float): Boolean {
        if (samples.size < 2) return false
        val width = samples.maxOf { it.x } - samples.minOf { it.x }
        val height = samples.maxOf { it.y } - samples.minOf { it.y }
        val pathLength = samples.zipWithNext().sumOf { (from, to) ->
            val dx = to.x - from.x
            val dy = to.y - from.y
            kotlin.math.sqrt(dx * dx + dy * dy).toDouble()
        }.toFloat()
        return width / writingAreaHeight < .07f &&
            height / writingAreaHeight < .07f &&
            pathLength / writingAreaHeight < .12f
    }

    private fun isPunctuation(char: Char): Boolean = char in
        "，。！？、；：,、､،.!?;:‘’“”\"'（）()《》〈〉【】[]…—-·~～/\\／＼@#￥$%&*+="
}
