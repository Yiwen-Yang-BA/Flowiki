package com.feng.suixinji.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelReasoningProfilesTest {
    @Test
    fun `step 3_7 is required with exactly three efforts`() {
        val profile = resolve("stepfun", "step-3.7-flash")

        assertEquals(ReasoningAvailability.REQUIRED, profile.availability)
        assertFalse(profile.canToggle)
        assertEquals(listOf("low", "medium", "high"), profile.efforts.map { it.id })
        assertEquals("medium", profile.defaultEffortId)
        assertTrue(profile.normalize(false, "low").enabled)
    }

    @Test
    fun `deepseek v4 is optional with only high and max`() {
        val profile = resolve("deepseek", "deepseek-v4-pro")

        assertEquals(ReasoningAvailability.OPTIONAL, profile.availability)
        assertEquals(ReasoningWireFormat.THINKING_TYPE_WITH_EFFORT, profile.wireFormat)
        assertEquals(listOf("high", "max"), profile.efforts.map { it.id })
        assertTrue(profile.defaultEnabled)
    }

    @Test
    fun `deepseek reasoner is required and has no fake effort selector`() {
        val profile = resolve("deepseek", "deepseek-reasoner")

        assertEquals(ReasoningAvailability.REQUIRED, profile.availability)
        assertTrue(profile.efforts.isEmpty())
        assertFalse(profile.hasEffortSelector)
        assertEquals(NormalizedReasoningSelection(true, null), profile.normalize(false, "low"))
    }

    @Test
    fun `OpenAI generations keep their distinct effort sets`() {
        assertEquals(
            listOf("low", "medium", "high", "xhigh", "max"),
            resolve("openai", "gpt-5.6").efforts.map { it.id },
        )
        assertEquals(
            listOf("medium", "high", "xhigh"),
            resolve("openai", "gpt-5.5-pro").efforts.map { it.id },
        )
        assertEquals(
            listOf("low", "medium", "high"),
            resolve("openai", "gpt-5.1").efforts.map { it.id },
        )
        assertEquals(
            listOf("high"),
            resolve("openai", "gpt-5-pro").efforts.map { it.id },
        )
        assertEquals(
            listOf("low", "medium", "high"),
            resolve("openai", "o3").efforts.map { it.id },
        )
    }

    @Test
    fun `OpenAI none is represented by disabled state not a fake button`() {
        val profile = resolve("openai", "gpt-5.1")

        assertEquals(ReasoningAvailability.OPTIONAL, profile.availability)
        assertEquals("none", profile.disabledEffortId)
        assertEquals(NormalizedReasoningSelection(false, "none"), profile.normalize(false, "high"))
    }

    @Test
    fun `new Anthropic models expose four or five adaptive levels`() {
        val four = resolve("anthropic", "claude-sonnet-4-6")
        val five = resolve("anthropic", "claude-opus-4-7")

        assertEquals(ReasoningWireFormat.ANTHROPIC_ADAPTIVE, four.wireFormat)
        assertEquals(ReasoningAvailability.OPTIONAL, four.availability)
        assertEquals(ReasoningAvailability.OPTIONAL, five.availability)
        assertEquals(listOf("low", "medium", "high", "max"), four.efforts.map { it.id })
        assertEquals(listOf("low", "medium", "high", "xhigh", "max"), five.efforts.map { it.id })
    }

    @Test
    fun `Anthropic Fable and Mythos 5 are required`() {
        val fable = resolve("anthropic", "claude-fable-5")
        val mythos = resolve("anthropic", "claude-mythos-5-20260701")

        assertEquals(ReasoningAvailability.REQUIRED, fable.availability)
        assertEquals(ReasoningAvailability.REQUIRED, mythos.availability)
        assertFalse(fable.canToggle)
        assertTrue(fable.normalize(false, "low").enabled)
    }

    @Test
    fun `older Anthropic thinking uses manual token budgets`() {
        val profile = resolve("anthropic", "claude-3-7-sonnet-20250219")

        assertEquals(ReasoningAvailability.OPTIONAL, profile.availability)
        assertEquals(ReasoningWireFormat.ANTHROPIC_MANUAL_BUDGET, profile.wireFormat)
        assertEquals(listOf(1_024, 4_096, 12_000, 32_000), profile.efforts.map { it.budgetTokens })
    }

    @Test
    fun `Gemini families do not all get the same controls`() {
        val pro = resolve("gemini-openai", "gemini-3.1-pro-preview")
        val flash = resolve("gemini-openai", "gemini-3-flash-preview")
        val legacy = resolve("gemini-openai", "gemini-2.0-flash")

        assertEquals(listOf("low", "medium", "high"), pro.efforts.map { it.id })
        assertEquals(listOf("minimal", "low", "medium", "high"), flash.efforts.map { it.id })
        assertEquals(ReasoningAvailability.UNSUPPORTED, legacy.availability)
    }

    @Test
    fun `Qwen hybrid and thinking-only models differ`() {
        val hybrid = resolve("qwen", "qwen3.6-plus")
        val thinkingOnly = resolve("qwen", "qwen3-235b-a22b-thinking-2507")

        assertEquals(ReasoningAvailability.OPTIONAL, hybrid.availability)
        assertEquals(ReasoningAvailability.REQUIRED, thinkingOnly.availability)
        assertTrue(hybrid.efforts.all { it.budgetTokens != null })
    }

    @Test
    fun `OpenRouter copies known upstream profile and changes only wire format`() {
        val direct = resolve("anthropic", "claude-opus-4.7")
        val routed = resolve("openrouter", "anthropic/claude-opus-4.7")

        assertEquals(direct.copy(wireFormat = ReasoningWireFormat.OPENROUTER_REASONING), routed)
    }

    @Test
    fun `unknown models remain unknown and emit no speculative selection`() {
        val profile = resolve("custom-openai", "future-mystery-model")

        assertEquals(ReasoningAvailability.UNKNOWN, profile.availability)
        assertEquals(ReasoningWireFormat.NONE, profile.wireFormat)
        assertEquals(NormalizedReasoningSelection(false, null), profile.normalize(true, "high"))
        assertNull(profile.defaultEffortId)
    }

    @Test
    fun `normalization repairs stale effort after model change`() {
        val profile = resolve("deepseek", "deepseek-v4-flash")

        assertEquals(NormalizedReasoningSelection(true, "high"), profile.normalize(true, "xhigh"))
    }

    @Test
    fun `GLM generations expose only their documented controls`() {
        val glm47 = resolve("glm", "glm-4.7")
        val glm51 = resolve("glm", "glm-5.1")

        assertEquals(ReasoningAvailability.OPTIONAL, glm47.availability)
        assertTrue(glm47.efforts.isEmpty())
        assertFalse(glm47.hasEffortSelector)
        assertEquals(ReasoningAvailability.OPTIONAL, glm51.availability)
        assertTrue(glm51.efforts.isEmpty())
        assertFalse(glm51.hasEffortSelector)

        val glm5v = resolve("glm", "glm-5v-turbo")
        assertEquals(ReasoningAvailability.OPTIONAL, glm5v.availability)
        assertEquals(ReasoningWireFormat.THINKING_TYPE, glm5v.wireFormat)
    }

    @Test
    fun `Kimi hybrid and thinking-only models differ`() {
        val hybrid = resolve("kimi", "kimi-k2.6")
        val thinkingOnly = resolve("kimi", "kimi-k2-thinking-turbo")

        assertEquals(ReasoningAvailability.OPTIONAL, hybrid.availability)
        assertEquals(ReasoningAvailability.REQUIRED, thinkingOnly.availability)
        assertEquals(ReasoningWireFormat.NONE, thinkingOnly.wireFormat)
        assertTrue(hybrid.efforts.isEmpty())
        assertFalse(thinkingOnly.canToggle)

        val code = resolve("kimi", "kimi-k2.7-code-highspeed")
        assertEquals(ReasoningAvailability.REQUIRED, code.availability)
        assertEquals(ReasoningWireFormat.NONE, code.wireFormat)
    }

    @Test
    fun `MiMo exposes a switch without a fake effort selector`() {
        val profile = resolve("mimo", "mimo-v2.5")

        assertEquals(ReasoningAvailability.OPTIONAL, profile.availability)
        assertEquals(ReasoningWireFormat.THINKING_TYPE, profile.wireFormat)
        assertTrue(profile.efforts.isEmpty())
        assertFalse(profile.hasEffortSelector)
        assertTrue(profile.defaultEnabled)
        assertEquals(NormalizedReasoningSelection(false, null), profile.normalize(false, null))
        assertEquals(NormalizedReasoningSelection(true, null), profile.normalize(true, null))

        assertEquals(
            ReasoningAvailability.UNKNOWN,
            resolve("mimo", "mimo-v2.5-tts").availability,
        )
    }

    @Test
    fun `LongCat 2 has a thinking switch and no effort levels`() {
        val profile = resolve("longcat", "LongCat-2.0")

        assertEquals(ReasoningAvailability.OPTIONAL, profile.availability)
        assertEquals(ReasoningWireFormat.THINKING_TYPE, profile.wireFormat)
        assertTrue(profile.efforts.isEmpty())
        assertFalse(profile.hasEffortSelector)
    }

    private fun resolve(provider: String, model: String) = ModelReasoningProfiles.resolve(
        AiEndpointConfig(
            capability = AiCapability.CHAT,
            providerId = provider,
            providerName = provider,
            protocol = if (provider == "anthropic") {
                AiProtocol.ANTHROPIC_MESSAGES
            } else {
                AiProtocol.OPENAI_COMPATIBLE
            },
            endpoint = "https://example.com/v1/chat/completions",
            model = model,
        ),
    )
}
