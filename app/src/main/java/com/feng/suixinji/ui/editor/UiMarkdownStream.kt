package com.feng.suixinji.ui.editor

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

internal data class UiMarkdownStreamResult(
    val result: Result<String>,
    val text: String,
    val snapshot: MarkdownSnapshot,
)

/**
 * Losslessly receives every network delta, but parses and publishes at most once per display
 * frame. The network producer never waits for Main; the first token and final state are flushed
 * immediately.
 */
internal suspend fun collectMarkdownStreamByFrame(
    stream: suspend (onDelta: suspend (String) -> Unit) -> Result<String>,
    onFrame: (MarkdownSnapshot) -> Unit,
    onFirstDelta: () -> Unit = {},
): UiMarkdownStreamResult = coroutineScope {
    val deltas = Channel<String>(Channel.UNLIMITED)
    val producer = async(Dispatchers.IO) {
        try {
            stream { delta ->
                if (delta.isNotEmpty() && !deltas.trySend(delta).isSuccess) {
                    throw CancellationException("Markdown stream consumer was closed")
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        } finally {
            deltas.close()
        }
    }

    val engine = IncrementalMarkdownEngine()
    withContext(Dispatchers.Default) { engine.beginStream() }
    val complete = StringBuilder()
    val pending = StringBuilder()
    var firstPublish = true

    val buffer = StringBuilder()

    while (true) {
        if (buffer.isEmpty()) {
            val received = deltas.receiveCatching()
            val first = received.getOrNull()
            if (first == null) {
                // Channel closed and buffer is empty, end stream
                break
            }
            buffer.append(first)
        }

        // Pull any currently buffered network chunks into the buffer
        while (true) {
            val next = deltas.tryReceive().getOrNull() ?: break
            buffer.append(next)
        }

        if (firstPublish) {
            onFirstDelta()
            firstPublish = false
        } else {
            withFrameNanos { }
        }

        // Determine step size (characters per frame) based on buffer lag
        val distance = buffer.length
        val step = when {
            distance > 150 -> 12
            distance > 80 -> 6
            distance > 30 -> 3
            else -> 1
        }

        val chunkLength = minOf(step, buffer.length)
        val chunk = buffer.substring(0, chunkLength)
        buffer.delete(0, chunkLength)

        complete.append(chunk)
        val snapshot = withContext(Dispatchers.Default) { engine.appendChunk(chunk) }
        onFrame(snapshot)
    }

    val networkResult = producer.await()
    if (buffer.isNotEmpty()) {
        val chunk = buffer.toString()
        complete.append(chunk)
        withContext(Dispatchers.Default) { engine.appendChunk(chunk) }
    }
    val finalSnapshot = withContext(Dispatchers.Default) { engine.finishStream() }
    onFrame(finalSnapshot)
    val partialText = complete.toString()
    val finalText = networkResult.getOrNull()?.takeIf { it.isNotEmpty() } ?: partialText
    UiMarkdownStreamResult(networkResult, finalText, finalSnapshot)
}
