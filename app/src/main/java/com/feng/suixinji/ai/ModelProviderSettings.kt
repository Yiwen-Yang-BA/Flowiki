package com.feng.suixinji.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AiCapability(val storageId: String, val title: String, val subtitle: String) {
    CHAT("chat", "聊天模型", "提问、改写与 Studio 对话"),
    IMAGE("image", "生图模型", "根据文字生成并插入图片"),
    EMBEDDING("embedding", "向量模型", "知识库检索与文档引用")
}

enum class AiProtocol(val storageId: String, val label: String) {
    OPENAI_COMPATIBLE("openai", "OpenAI 兼容"),
    ANTHROPIC_MESSAGES("anthropic", "Anthropic Messages")
}

data class AiEndpointConfig(
    val capability: AiCapability,
    val providerId: String,
    val providerName: String,
    val protocol: AiProtocol,
    val endpoint: String,
    val model: String,
    val enabled: Boolean = true
) {
    val isLocallyValid: Boolean
        get() = enabled && endpoint.startsWith("https://") && model.isNotBlank()
}

data class ModelProviderSettings(
    val chat: AiEndpointConfig = AiEndpointConfig(
        capability = AiCapability.CHAT,
        providerId = "custom-openai",
        providerName = "自定义 OpenAI 兼容",
        protocol = AiProtocol.OPENAI_COMPATIBLE,
        endpoint = "",
        model = ""
    ),
    val image: AiEndpointConfig = AiEndpointConfig(
        capability = AiCapability.IMAGE,
        providerId = "custom-openai",
        providerName = "自定义 OpenAI 兼容",
        protocol = AiProtocol.OPENAI_COMPATIBLE,
        endpoint = "",
        model = ""
    ),
    val embedding: AiEndpointConfig = AiEndpointConfig(
        capability = AiCapability.EMBEDDING,
        providerId = "custom-openai",
        providerName = "自定义 OpenAI 兼容",
        protocol = AiProtocol.OPENAI_COMPATIBLE,
        endpoint = "",
        model = ""
    )
) {
    operator fun get(capability: AiCapability): AiEndpointConfig = when (capability) {
        AiCapability.CHAT -> chat
        AiCapability.IMAGE -> image
        AiCapability.EMBEDDING -> embedding
    }

    fun with(capability: AiCapability, config: AiEndpointConfig): ModelProviderSettings = when (capability) {
        AiCapability.CHAT -> copy(chat = config)
        AiCapability.IMAGE -> copy(image = config)
        AiCapability.EMBEDDING -> copy(embedding = config)
    }
}

data class ProviderPreset(
    val id: String,
    val name: String,
    val protocol: AiProtocol,
    val endpoints: Map<AiCapability, String>
) {
    fun supports(capability: AiCapability): Boolean = endpoints.containsKey(capability)
}

/**
 * 这里只保存公开的协议端点，不包含模型 ID 或任何开发者密钥。
 * “自定义兼容厂商”让没有列出的服务同样可接入，不需要等待应用更新厂商清单。
 */
object ProviderCatalog {
    val presets = listOf(
        ProviderPreset(
            "openai", "OpenAI", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(
                AiCapability.CHAT to "https://api.openai.com/v1/chat/completions",
                AiCapability.IMAGE to "https://api.openai.com/v1/images/generations",
                AiCapability.EMBEDDING to "https://api.openai.com/v1/embeddings"
            )
        ),
        ProviderPreset(
            "anthropic", "Anthropic", AiProtocol.ANTHROPIC_MESSAGES,
            mapOf(AiCapability.CHAT to "https://api.anthropic.com/v1/messages")
        ),
        ProviderPreset(
            "openrouter", "OpenRouter", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://openrouter.ai/api/v1/chat/completions")
        ),
        ProviderPreset(
            "deepseek", "DeepSeek", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://api.deepseek.com/chat/completions")
        ),
        ProviderPreset(
            "gemini-openai", "Google Gemini（兼容接口）", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions")
        ),
        ProviderPreset(
            "qwen", "阿里云百炼 / Qwen", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(
                AiCapability.CHAT to "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
                AiCapability.EMBEDDING to "https://dashscope.aliyuncs.com/compatible-mode/v1/embeddings"
            )
        ),
        ProviderPreset(
            "glm", "智谱 GLM", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://open.bigmodel.cn/api/paas/v4/chat/completions")
        ),
        ProviderPreset(
            "kimi", "Kimi（Moonshot AI）", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://api.moonshot.cn/v1/chat/completions")
        ),
        ProviderPreset(
            "mimo", "Xiaomi MiMo", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://api.xiaomimimo.com/v1/chat/completions")
        ),
        ProviderPreset(
            "longcat", "LongCat（美团）", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://api.longcat.chat/openai/v1/chat/completions")
        ),
        ProviderPreset(
            "siliconflow", "SiliconFlow", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(
                AiCapability.CHAT to "https://api.siliconflow.cn/v1/chat/completions",
                AiCapability.IMAGE to "https://api.siliconflow.cn/v1/images/generations",
                AiCapability.EMBEDDING to "https://api.siliconflow.cn/v1/embeddings"
            )
        ),
        // 阶跃 Plan（agentic 规划接口）与标准 /v1/chat/completions 配额独立；
        // 自备密钥的用户多为 Plan 产品，默认走 step_plan 路径。
        ProviderPreset(
            "stepfun", "阶跃星辰 Plan（自备密钥）", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(AiCapability.CHAT to "https://api.stepfun.com/step_plan/v1/chat/completions")
        ),
        ProviderPreset(
            "stepfun-standard", "阶跃星辰 标准接口（自备密钥）", AiProtocol.OPENAI_COMPATIBLE,
            mapOf(
                AiCapability.CHAT to "https://api.stepfun.com/v1/chat/completions",
                AiCapability.IMAGE to "https://api.stepfun.com/v1/images/generations"
            )
        ),
        ProviderPreset(
            "custom-openai", "自定义 OpenAI 兼容", AiProtocol.OPENAI_COMPATIBLE,
            AiCapability.entries.associateWith { "" }
        ),
        ProviderPreset(
            "custom-anthropic", "自定义 Anthropic 兼容", AiProtocol.ANTHROPIC_MESSAGES,
            mapOf(AiCapability.CHAT to "")
        )
    )

    fun forCapability(capability: AiCapability): List<ProviderPreset> = presets.filter { it.supports(capability) }

    fun find(id: String): ProviderPreset? = presets.firstOrNull { it.id == id }
}

/**
 * 非敏感的端点/模型信息可普通持久化；API Key 使用 Android Keystore 中不可导出的
 * AES-256-GCM 密钥加密，Preferences 里只存在 IV + 密文。密钥不会写入 BuildConfig、
 * 资源、SavedState、日志或备份。
 */
object ModelProviderSettingsStore {
    private const val PREFS = "model_provider_settings_v1"
    private const val SETTINGS_KEY = "settings"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "suixinji_model_credentials_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun load(context: Context): ModelProviderSettings {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(SETTINGS_KEY, null) ?: return ModelProviderSettings()
        return runCatching {
            val root = JSONObject(raw)
            ModelProviderSettings(
                chat = root.optJSONObject(AiCapability.CHAT.storageId)
                    ?.toConfig(AiCapability.CHAT) ?: ModelProviderSettings().chat,
                image = root.optJSONObject(AiCapability.IMAGE.storageId)
                    ?.toConfig(AiCapability.IMAGE) ?: ModelProviderSettings().image,
                embedding = root.optJSONObject(AiCapability.EMBEDDING.storageId)
                    ?.toConfig(AiCapability.EMBEDDING) ?: ModelProviderSettings().embedding
            )
        }.getOrDefault(ModelProviderSettings())
    }

    fun saveConfig(context: Context, settings: ModelProviderSettings) {
        val root = JSONObject()
        AiCapability.entries.forEach { capability ->
            val config = settings[capability]
            root.put(capability.storageId, JSONObject()
                .put("provider_id", config.providerId)
                .put("provider_name", config.providerName)
                .put("protocol", config.protocol.storageId)
                .put("endpoint", config.endpoint.trim())
                .put("model", config.model.trim())
                .put("enabled", config.enabled)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(SETTINGS_KEY, root.toString()).commit()
    }

    fun saveApiKey(context: Context, config: AiEndpointConfig, apiKey: String) {
        val normalized = apiKey.trim()
        if (normalized.isEmpty()) {
            clearApiKey(context, config)
            return
        }
        val binding = credentialBinding(config)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))
        val payload = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(secretPreferenceKey(config), payload).commit()
    }

    fun readApiKey(context: Context, config: AiEndpointConfig): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val preferenceKey = secretPreferenceKey(config)
        val payload = prefs.getString(preferenceKey, null) ?: return null
        return runCatching {
            val binding = credentialBinding(config)
            val separator = payload.indexOf(':')
            require(separator > 0)
            val iv = Base64.decode(payload.substring(0, separator), Base64.NO_WRAP)
            val encrypted = Base64.decode(payload.substring(separator + 1), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            cipher.updateAAD(binding.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrElse {
            // 系统迁移或 Keystore 重置后密文不可恢复；直接丢弃，绝不回退明文。
            prefs.edit().remove(preferenceKey).apply()
            null
        }
    }

    fun hasApiKey(context: Context, config: AiEndpointConfig): Boolean =
        !readApiKey(context, config).isNullOrBlank()

    fun clearApiKey(context: Context, config: AiEndpointConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(secretPreferenceKey(config)).commit()
    }

    private fun credentialBinding(config: AiEndpointConfig): String {
        val uri = URI(config.endpoint.trim())
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null) {
            "API 地址必须是无内嵌账号信息的 HTTPS 地址"
        }
        val authority = buildString {
            append(uri.host.lowercase())
            if (uri.port >= 0) append(':').append(uri.port)
        }
        return listOf(
            config.capability.storageId,
            config.protocol.storageId,
            authority
        ).joinToString("|")
    }

    private fun secretPreferenceKey(config: AiEndpointConfig): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(credentialBinding(config).toByteArray(Charsets.UTF_8))
        val id = Base64.encodeToString(digest, Base64.NO_WRAP or Base64.URL_SAFE)
            .trimEnd('=').take(22)
        return "secret_${config.capability.storageId}_$id"
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private fun JSONObject.toConfig(capability: AiCapability): AiEndpointConfig {
        val protocolId = optString("protocol", AiProtocol.OPENAI_COMPATIBLE.storageId)
        val protocol = AiProtocol.entries.firstOrNull { it.storageId == protocolId }
            ?: AiProtocol.OPENAI_COMPATIBLE
        return AiEndpointConfig(
            capability = capability,
            providerId = optString("provider_id", "custom-openai"),
            providerName = optString("provider_name", "自定义 OpenAI 兼容"),
            protocol = protocol,
            endpoint = optString("endpoint"),
            model = optString("model"),
            enabled = optBoolean("enabled", true)
        )
    }
}
