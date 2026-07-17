package com.feng.suixinji.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.feng.suixinji.R

/** Keeps provider branding in one place so every model-settings surface stays consistent. */
@DrawableRes
internal fun providerLogoResource(providerId: String): Int? = when (providerId) {
    "openai" -> R.drawable.ic_provider_openai
    "anthropic" -> R.drawable.ic_provider_anthropic
    "openrouter" -> R.drawable.ic_provider_openrouter
    "deepseek" -> R.drawable.ic_provider_deepseek
    "gemini-openai" -> R.drawable.ic_provider_gemini
    "qwen" -> R.drawable.ic_provider_qwen
    "glm" -> R.drawable.ic_provider_glm
    "kimi" -> R.drawable.ic_provider_kimi
    "mimo" -> R.drawable.ic_provider_mimo
    "longcat" -> R.drawable.ic_provider_longcat
    "siliconflow" -> R.drawable.ic_provider_siliconflow
    "stepfun", "stepfun-standard" -> R.drawable.ic_provider_stepfun
    else -> null
}

@Composable
internal fun ProviderLogo(
    providerId: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val resource = providerLogoResource(providerId)
    if (resource == null) {
        Icon(
            imageVector = Icons.Filled.Hub,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )
    } else {
        Icon(
            painter = painterResource(resource),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )
    }
}
