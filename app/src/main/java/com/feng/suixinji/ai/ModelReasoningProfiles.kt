package com.feng.suixinji.ai

import java.util.Locale

/** Whether a model's reasoning mode can be controlled by the caller. */
enum class ReasoningAvailability {
    UNKNOWN,
    UNSUPPORTED,
    OPTIONAL,
    REQUIRED,
}

/** The request dialect used to serialize the normalized reasoning selection. */
enum class ReasoningWireFormat {
    NONE,
    OPENAI_EFFORT,
    OPENROUTER_REASONING,
    ANTHROPIC_ADAPTIVE,
    ANTHROPIC_MANUAL_BUDGET,
    THINKING_TYPE,
    THINKING_TYPE_WITH_EFFORT,
    QWEN_THINKING,
}

data class ReasoningEffortOption(
    val id: String,
    val label: String,
    val budgetTokens: Int? = null,
)

data class NormalizedReasoningSelection(
    val enabled: Boolean,
    val effortId: String?,
)

/**
 * A UI-safe description of the controls that a concrete model actually supports.
 *
 * [disabledEffortId] is used by APIs such as OpenAI where "off" is itself an effort
 * value (`none`). APIs with a separate boolean switch leave it null.
 */
data class ModelReasoningProfile(
    val availability: ReasoningAvailability,
    val wireFormat: ReasoningWireFormat,
    val defaultEnabled: Boolean,
    val efforts: List<ReasoningEffortOption> = emptyList(),
    val defaultEffortId: String? = efforts.firstOrNull()?.id,
    val disabledEffortId: String? = null,
) {
    val canToggle: Boolean
        get() = availability == ReasoningAvailability.OPTIONAL

    val hasEffortSelector: Boolean
        get() = availability != ReasoningAvailability.UNSUPPORTED &&
            availability != ReasoningAvailability.UNKNOWN && efforts.size > 1

    /**
     * Removes stale UI state after a model change. Unknown/unsupported models never
     * receive speculative reasoning fields; required models can never be disabled.
     */
    fun normalize(enabled: Boolean, effortId: String?): NormalizedReasoningSelection {
        if (availability == ReasoningAvailability.UNKNOWN ||
            availability == ReasoningAvailability.UNSUPPORTED
        ) {
            return NormalizedReasoningSelection(enabled = false, effortId = null)
        }

        val normalizedEnabled = when (availability) {
            ReasoningAvailability.REQUIRED -> true
            ReasoningAvailability.OPTIONAL -> enabled
            ReasoningAvailability.UNKNOWN,
            ReasoningAvailability.UNSUPPORTED,
            -> false
        }
        if (!normalizedEnabled) {
            return NormalizedReasoningSelection(enabled = false, effortId = disabledEffortId)
        }

        val requestedId = effortId?.lowercase(Locale.ROOT)
        val selected = efforts.firstOrNull { it.id.lowercase(Locale.ROOT) == requestedId }
            ?: efforts.firstOrNull { it.id == defaultEffortId }
            ?: efforts.firstOrNull()
        return NormalizedReasoningSelection(enabled = true, effortId = selected?.id)
    }
}

/** Model-name based capability resolver. It deliberately returns UNKNOWN instead of guessing. */
object ModelReasoningProfiles {
    private val low = ReasoningEffortOption("low", "低")
    private val medium = ReasoningEffortOption("medium", "中")
    private val high = ReasoningEffortOption("high", "高")
    private val max = ReasoningEffortOption("max", "最大")
    private val minimal = ReasoningEffortOption("minimal", "极简")
    private val xhigh = ReasoningEffortOption("xhigh", "极高")

    private val manualBudgets = listOf(
        ReasoningEffortOption("1024", "简短", budgetTokens = 1_024),
        ReasoningEffortOption("4096", "标准", budgetTokens = 4_096),
        ReasoningEffortOption("12000", "深入", budgetTokens = 12_000),
        ReasoningEffortOption("32000", "最长", budgetTokens = 32_000),
    )

    private val qwenBudgets = listOf(
        ReasoningEffortOption("1024", "简短", budgetTokens = 1_024),
        ReasoningEffortOption("4096", "标准", budgetTokens = 4_096),
        ReasoningEffortOption("16384", "深入", budgetTokens = 16_384),
        ReasoningEffortOption("32768", "最长", budgetTokens = 32_768),
    )

    val unknown = ModelReasoningProfile(
        availability = ReasoningAvailability.UNKNOWN,
        wireFormat = ReasoningWireFormat.NONE,
        defaultEnabled = false,
    )

    val unsupported = ModelReasoningProfile(
        availability = ReasoningAvailability.UNSUPPORTED,
        wireFormat = ReasoningWireFormat.NONE,
        defaultEnabled = false,
    )

    fun resolve(config: AiEndpointConfig): ModelReasoningProfile {
        if (config.capability != AiCapability.CHAT) return unsupported
        val model = config.model.trim().lowercase(Locale.ROOT)
        if (model.isEmpty()) return unknown

        if (config.providerId == "openrouter" || config.endpoint.contains("openrouter.ai", ignoreCase = true)) {
            val upstream = model.substringAfter('/', model)
            val upstreamProvider = model.substringBefore('/', "")
            val resolved = resolveKnownModel(upstream, upstreamProvider, config.protocol)
            return if (resolved.availability == ReasoningAvailability.UNKNOWN) resolved
            else resolved.copy(
                wireFormat = if (resolved.availability == ReasoningAvailability.UNSUPPORTED) {
                    ReasoningWireFormat.NONE
                } else {
                    ReasoningWireFormat.OPENROUTER_REASONING
                },
            )
        }

        return resolveKnownModel(model, config.providerId.lowercase(Locale.ROOT), config.protocol)
    }

    private fun resolveKnownModel(
        model: String,
        providerId: String,
        protocol: AiProtocol,
    ): ModelReasoningProfile {
        // Wire formats are gateway-specific. Only use native fields for the
        // bundled official providers (or their OpenRouter namespace); a custom
        // gateway with the same model name stays UNKNOWN instead of receiving
        // speculative vendor fields.
        if (providerId in setOf("glm", "z-ai", "zhipuai")) return glm(model)
        if (providerId in setOf("kimi", "moonshot", "moonshotai")) {
            return kimi(model)
        }
        if (providerId in setOf("mimo", "xiaomi")) return mimo(model)
        if (providerId in setOf("longcat", "meituan")) return longCat(model)
        if (providerId.startsWith("stepfun") || model.startsWith("step-")) return step(model)
        if (providerId == "deepseek" || model.startsWith("deepseek-")) return deepSeek(model)
        if (providerId == "anthropic" || providerId == "custom-anthropic" ||
            protocol == AiProtocol.ANTHROPIC_MESSAGES || model.startsWith("claude-")
        ) return anthropic(model)
        if (providerId == "qwen" || model.startsWith("qwen") || model.startsWith("qwq")) return qwen(model)
        if (providerId == "gemini-openai" || providerId == "google" || model.startsWith("gemini-")) {
            return gemini(model)
        }
        if (providerId == "openai" || model.startsWith("gpt-") || model.matches(Regex("o[134].*"))) {
            return openAi(model)
        }
        return unknown
    }

    private fun glm(model: String): ModelReasoningProfile = when {
        // These hybrid-thinking generations expose only enabled/disabled. Do not
        // invent low/medium/high buttons for them.
        model.startsWith("glm-5.1") || model == "glm-5" || model.startsWith("glm-5-") ||
            model.startsWith("glm-5v-") ||
            model.startsWith("glm-4.7") || model.startsWith("glm-4.6") ||
            model.startsWith("glm-4.5") -> optional(
                ReasoningWireFormat.THINKING_TYPE,
                defaultEnabled = true,
            )
        else -> unknown
    }

    private fun kimi(model: String): ModelReasoningProfile = when {
        // Thinking-only aliases reject a disabled switch and do not require a
        // thinking object at all; the selected model itself enables reasoning.
        model.startsWith("kimi-k2-thinking") || model.startsWith("kimi-k2.7-code") ->
            required(ReasoningWireFormat.NONE)
        model.startsWith("kimi-k2.6") || model.startsWith("kimi-k2.5") -> optional(
            ReasoningWireFormat.THINKING_TYPE,
            defaultEnabled = true,
        )
        else -> unknown
    }

    private fun mimo(model: String): ModelReasoningProfile = when {
        // MiMo Chat Completions controls thinking with thinking.type. Its
        // reasoning-effort field belongs to the separate Responses API.
        model == "mimo-v2.5" || model.startsWith("mimo-v2.5-pro") -> optional(
            ReasoningWireFormat.THINKING_TYPE,
            defaultEnabled = true,
        )
        else -> unknown
    }

    private fun longCat(model: String): ModelReasoningProfile = when {
        model == "longcat-2.0" || model.startsWith("longcat-2.0-") -> optional(
            ReasoningWireFormat.THINKING_TYPE,
            defaultEnabled = true,
        )
        else -> unknown
    }

    private fun step(model: String): ModelReasoningProfile = when {
        model.startsWith("step-3.7-flash") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high),
            default = "medium",
        )
        model.startsWith("step-3.5-flash") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high),
            default = "medium",
        )
        else -> unknown
    }

    private fun deepSeek(model: String): ModelReasoningProfile = when {
        model == "deepseek-reasoner" || model.contains("r1") || model.contains("speciale") ->
            required(ReasoningWireFormat.THINKING_TYPE)
        model.startsWith("deepseek-v4-") -> optional(
            ReasoningWireFormat.THINKING_TYPE_WITH_EFFORT,
            efforts = listOf(high, max),
            default = "high",
            defaultEnabled = true,
        )
        model == "deepseek-chat" -> unsupported
        model.contains("v3.1") || model.contains("v3.2") -> optional(
            ReasoningWireFormat.THINKING_TYPE,
            defaultEnabled = false,
        )
        else -> unknown
    }

    private fun openAi(model: String): ModelReasoningProfile = when {
        // Chat aliases are intentionally non-reasoning even though their name contains GPT-5.
        model.contains("chat") || model.startsWith("gpt-4") || model.startsWith("gpt-3") -> unsupported

        // The original GPT-5 Pro exposes one fixed, mandatory effort.
        model == "gpt-5-pro" || model.startsWith("gpt-5-pro-") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(high),
            default = "high",
        )

        // GPT-5.5 Pro always reasons and exposes its own three-level range.
        Regex("gpt-5\\.5-pro(?:-|$)").containsMatchIn(model) -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(medium, high, xhigh),
            default = "high",
        )

        // GPT-5.1 can genuinely turn reasoning off via reasoning_effort=none.
        model.startsWith("gpt-5.1") && !model.contains("codex") -> optional(
            ReasoningWireFormat.OPENAI_EFFORT,
            efforts = listOf(low, medium, high),
            default = "medium",
            defaultEnabled = false,
            disabled = "none",
        )

        // GPT-5.6 exposes five enabled levels; `none` is represented by the switch.
        model.startsWith("gpt-5.6") -> optional(
            ReasoningWireFormat.OPENAI_EFFORT,
            efforts = listOf(low, medium, high, xhigh, max),
            default = "medium",
            defaultEnabled = true,
            disabled = "none",
        )

        model.startsWith("gpt-5.5") -> optional(
            ReasoningWireFormat.OPENAI_EFFORT,
            efforts = listOf(low, medium, high, xhigh),
            default = "medium",
            defaultEnabled = true,
            disabled = "none",
        )

        model.startsWith("gpt-5.1-codex-max") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high, xhigh),
            default = "medium",
        )
        model.startsWith("gpt-5.1-codex") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high),
            default = "medium",
        )
        model.startsWith("gpt-5") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(minimal, low, medium, high),
            default = "medium",
        )

        model == "o1-mini" || model.startsWith("o1-mini-") || model.startsWith("o1-preview") ->
            required(ReasoningWireFormat.OPENAI_EFFORT)
        model.matches(Regex("o[134](?:-.*)?")) -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high),
            default = "medium",
        )
        else -> unknown
    }

    private fun anthropic(model: String): ModelReasoningProfile = when {
        // Fable/Mythos 5 are thinking-only families.
        model.hasAnthropicVersion("fable", "5") || model.hasAnthropicVersion("mythos", "5") -> required(
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE,
            listOf(low, medium, high, xhigh, max),
            default = "high",
        )
        // Opus 4.7+ and Sonnet 5 can omit adaptive thinking, and add xhigh.
        model.hasAnthropicVersion("opus", "4.7") || model.hasAnthropicVersion("opus", "4.8") ||
            model.hasAnthropicVersion("opus", "5") || model.hasAnthropicVersion("sonnet", "5") -> optional(
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE,
            listOf(low, medium, high, xhigh, max),
            default = "high",
            defaultEnabled = true,
        )
        // Opus/Sonnet 4.6 introduced four-level adaptive thinking, which can be omitted.
        model.hasAnthropicVersion("opus", "4.6") || model.hasAnthropicVersion("sonnet", "4.6") -> optional(
            ReasoningWireFormat.ANTHROPIC_ADAPTIVE,
            listOf(low, medium, high, max),
            default = "high",
            defaultEnabled = true,
        )
        // Earlier extended-thinking models use an explicit token budget and may be disabled.
        model.contains("3-7-sonnet") || model.contains("3.7-sonnet") ||
            model.contains("opus-4") || model.contains("sonnet-4") -> optional(
            ReasoningWireFormat.ANTHROPIC_MANUAL_BUDGET,
            manualBudgets,
            default = "4096",
            defaultEnabled = false,
        )
        model.startsWith("claude-3") || model.startsWith("claude-2") -> unsupported
        else -> unknown
    }

    private fun gemini(model: String): ModelReasoningProfile = when {
        model.contains("gemini-3.1-pro") || model.contains("gemini-3-pro") -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(low, medium, high),
            default = "high",
        )
        model.contains("gemini-3") && (model.contains("flash") || model.contains("lite")) -> required(
            ReasoningWireFormat.OPENAI_EFFORT,
            listOf(minimal, low, medium, high),
            default = if (model.contains("lite")) "minimal" else "high",
        )
        model.contains("gemini-2.5-pro") -> required(ReasoningWireFormat.OPENAI_EFFORT)
        model.contains("gemini-2.5-flash") -> optional(
            ReasoningWireFormat.OPENAI_EFFORT,
            defaultEnabled = true,
        )
        model.startsWith("gemini-2") || model.startsWith("gemini-1") -> unsupported
        else -> unknown
    }

    private fun qwen(model: String): ModelReasoningProfile = when {
        model.contains("-thinking") || model.startsWith("qwq") -> required(
            ReasoningWireFormat.QWEN_THINKING,
            qwenBudgets,
            default = "16384",
        )
        model.startsWith("qwen3.7") || model.startsWith("qwen3.6") || model.startsWith("qwen3.5") ->
            optional(
                ReasoningWireFormat.QWEN_THINKING,
                qwenBudgets,
                default = "16384",
                defaultEnabled = true,
            )
        model.startsWith("qwen3-") -> optional(
            ReasoningWireFormat.QWEN_THINKING,
            qwenBudgets,
            default = "16384",
            defaultEnabled = true,
        )
        model == "qwen-plus" || model.startsWith("qwen-plus-") ||
            model == "qwen-max" || model.startsWith("qwen-max-") ||
            model == "qwen-flash" || model.startsWith("qwen-flash-") ||
            model == "qwen-turbo" || model.startsWith("qwen-turbo-") -> optional(
            ReasoningWireFormat.QWEN_THINKING,
            qwenBudgets,
            default = "4096",
            defaultEnabled = false,
        )
        model.startsWith("qwen2") || model.startsWith("qwen1") -> unsupported
        else -> unknown
    }

    private fun String.hasAnthropicVersion(family: String, version: String): Boolean {
        return sequenceOf(version, version.replace('.', '-')).any { versionToken ->
            Regex("(?:^|-)${Regex.escape(family)}-${Regex.escape(versionToken)}(?:-|$)")
                .containsMatchIn(this)
        }
    }

    private fun required(
        wire: ReasoningWireFormat,
        efforts: List<ReasoningEffortOption> = emptyList(),
        default: String? = efforts.firstOrNull()?.id,
    ) = ModelReasoningProfile(
        availability = ReasoningAvailability.REQUIRED,
        wireFormat = wire,
        defaultEnabled = true,
        efforts = efforts,
        defaultEffortId = default,
    )

    private fun optional(
        wire: ReasoningWireFormat,
        efforts: List<ReasoningEffortOption> = emptyList(),
        default: String? = efforts.firstOrNull()?.id,
        defaultEnabled: Boolean,
        disabled: String? = null,
    ) = ModelReasoningProfile(
        availability = ReasoningAvailability.OPTIONAL,
        wireFormat = wire,
        defaultEnabled = defaultEnabled,
        efforts = efforts,
        defaultEffortId = default,
        disabledEffortId = disabled,
    )
}

/** Small injectable facade for callers that prefer a resolver instance. */
class ModelReasoningProfileResolver {
    fun resolve(config: AiEndpointConfig): ModelReasoningProfile = ModelReasoningProfiles.resolve(config)
}
