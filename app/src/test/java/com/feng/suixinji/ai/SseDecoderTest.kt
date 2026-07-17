package com.feng.suixinji.ai

import kotlinx.coroutines.runBlocking
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class SseDecoderTest {
    @Test
    fun supportsCrLfCommentsIdsAndMultilineData() = runBlocking {
        val source = Buffer().writeUtf8(
            ": keep-alive\r\nid: 7\r\nevent: message\r\ndata: first\r\ndata: second\r\n\r\n",
        )
        val events = mutableListOf<SseEvent>()

        SseDecoder.read(source) { event -> events += event; true }

        assertEquals(listOf(SseEvent("message", "first\nsecond", "7")), events)
    }

    @Test
    fun falseFromConsumerStopsBeforeLaterEvents() = runBlocking {
        val source = Buffer().writeUtf8("data: [DONE]\n\ndata: should-not-arrive\n\n")
        val events = mutableListOf<String>()

        SseDecoder.read(source) { event ->
            events += event.data
            false
        }

        assertEquals(listOf("[DONE]"), events)
    }

    @Test
    fun dispatchesFinalEventAtEofWithoutBlankLine() = runBlocking {
        val source = Buffer().writeUtf8("data: final")
        val events = mutableListOf<String>()

        SseDecoder.read(source) { event -> events += event.data; true }

        assertEquals(listOf("final"), events)
    }
}
