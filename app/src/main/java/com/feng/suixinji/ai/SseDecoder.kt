package com.feng.suixinji.ai

import okio.BufferedSource

internal data class SseEvent(val type: String, val data: String, val id: String?)

/** Minimal WHATWG event-stream decoder shared by OpenAI- and Anthropic-compatible endpoints. */
internal object SseDecoder {
    suspend fun read(source: BufferedSource, onEvent: suspend (SseEvent) -> Boolean) {
        var eventType = ""
        var eventId: String? = null
        val data = StringBuilder()

        suspend fun dispatch(): Boolean {
            if (data.isEmpty()) {
                eventType = ""
                return true
            }
            if (data.lastOrNull() == '\n') data.setLength(data.length - 1)
            val keepReading = onEvent(SseEvent(eventType, data.toString(), eventId))
            data.setLength(0)
            eventType = ""
            return keepReading
        }

        while (true) {
            val line = source.readUtf8Line()
            if (line == null) {
                dispatch()
                return
            }
            require(line.length <= MAX_LINE_CHARS) { "模型流单行数据过长" }
            if (line.isEmpty()) {
                if (!dispatch()) return
                continue
            }
            if (line.startsWith(':')) continue
            val colon = line.indexOf(':')
            val field = if (colon < 0) line else line.substring(0, colon)
            val rawValue = if (colon < 0) "" else line.substring(colon + 1)
            val value = rawValue.removePrefix(" ")
            when (field) {
                "data" -> {
                    require(data.length + value.length <= MAX_EVENT_CHARS) { "模型流事件数据过长" }
                    data.append(value).append('\n')
                }
                "event" -> eventType = value
                "id" -> if ('\u0000' !in value) eventId = value
            }
        }
    }

    private const val MAX_LINE_CHARS = 1_048_576
    private const val MAX_EVENT_CHARS = 2_097_152
}
