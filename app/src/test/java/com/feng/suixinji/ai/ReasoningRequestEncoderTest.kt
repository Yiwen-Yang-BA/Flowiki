package com.feng.suixinji.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasoningRequestEncoderTest {
    @Test
    fun `native hybrid providers send only thinking type`() {
        listOf(
            "glm" to "glm-5.1",
            "kimi" to "kimi-k2.6",
            "mimo" to "mimo-v2.5",
            "longcat" to "LongCat-2.0",
        ).forEach { (provider, model) ->
            val encoded = ReasoningRequestEncoder.encode(
                config(provider, model),
                ChatOptions(thinking = true, effortId = "high"),
            )

            assertEquals("$provider should use thinking.type", "enabled", encoded.thinkingType)
            assertNull("$provider must not receive reasoning_effort", encoded.reasoningEffort)
            assertNull(encoded.openRouter)
            assertNull(encoded.qwenEnabled)
        }
    }

    @Test
    fun `thinking-only Kimi sends no redundant fields`() {
        val encoded = ReasoningRequestEncoder.encode(
            config("kimi", "kimi-k2-thinking"),
            ChatOptions(thinking = false, effortId = "high"),
        )

        assertEquals(OpenAiReasoningParameters(), encoded)
    }

    @Test
    fun `unspecified option follows documented model default`() {
        assertEquals(
            "enabled",
            ReasoningRequestEncoder.encode(
                config("mimo", "mimo-v2.5-pro"),
                ChatOptions(),
            ).thinkingType,
        )
    }

    @Test
    fun `custom gateway with vendor model name receives no guessed fields`() {
        val encoded = ReasoningRequestEncoder.encode(
            config("custom-openai", "glm-5.1"),
            ChatOptions(thinking = true, effortId = "high"),
        )

        assertEquals(OpenAiReasoningParameters(), encoded)
    }

    private fun config(provider: String, model: String) = AiEndpointConfig(
        capability = AiCapability.CHAT,
        providerId = provider,
        providerName = provider,
        protocol = AiProtocol.OPENAI_COMPATIBLE,
        endpoint = "https://example.com/v1/chat/completions",
        model = model,
    )
}
