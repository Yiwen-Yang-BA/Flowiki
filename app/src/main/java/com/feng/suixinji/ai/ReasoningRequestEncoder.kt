package com.feng.suixinji.ai

/** Pure request-shape description, kept independent from Android/JSON for unit tests. */
internal data class OpenRouterReasoningParameters(
    val enabled: Boolean,
    val effort: String? = null,
)

internal data class OpenAiReasoningParameters(
    val reasoningEffort: String? = null,
    val openRouter: OpenRouterReasoningParameters? = null,
    val thinkingType: String? = null,
    val qwenEnabled: Boolean? = null,
    val qwenBudget: Int? = null,
)

internal object ReasoningRequestEncoder {
    fun encode(
        config: AiEndpointConfig,
        options: ChatOptions,
    ): OpenAiReasoningParameters {
        val profile = ModelReasoningProfiles.resolve(config)
        val selection = profile.normalize(options.thinking ?: profile.defaultEnabled, options.effortId)
        return when (profile.wireFormat) {
            ReasoningWireFormat.OPENAI_EFFORT -> OpenAiReasoningParameters(
                reasoningEffort = selection.effortId,
            )
            ReasoningWireFormat.OPENROUTER_REASONING -> OpenAiReasoningParameters(
                openRouter = OpenRouterReasoningParameters(
                    enabled = selection.enabled,
                    effort = selection.effortId.takeIf { selection.enabled },
                ),
            )
            ReasoningWireFormat.THINKING_TYPE -> OpenAiReasoningParameters(
                thinkingType = if (selection.enabled) "enabled" else "disabled",
            )
            ReasoningWireFormat.THINKING_TYPE_WITH_EFFORT -> OpenAiReasoningParameters(
                thinkingType = if (selection.enabled) "enabled" else "disabled",
                reasoningEffort = selection.effortId.takeIf { selection.enabled },
            )
            ReasoningWireFormat.QWEN_THINKING -> OpenAiReasoningParameters(
                qwenEnabled = selection.enabled,
                qwenBudget = if (selection.enabled) {
                    profile.efforts
                        .firstOrNull { it.id == selection.effortId }
                        ?.budgetTokens
                } else {
                    null
                },
            )
            ReasoningWireFormat.NONE,
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE,
            ReasoningWireFormat.ANTHROPIC_MANUAL_BUDGET,
            -> OpenAiReasoningParameters()
        }
    }
}
