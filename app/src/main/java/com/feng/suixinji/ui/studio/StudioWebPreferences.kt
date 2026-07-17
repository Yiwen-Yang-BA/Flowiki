package com.feng.suixinji.ui.studio

import android.content.Context

/** Non-sensitive Studio web preferences. Model credentials remain in the Keystore-backed store. */
object StudioWebPreferences {
    private const val PREFS = "studio_web_preferences_v1"
    private const val ENABLED = "enabled"
    private const val ENGINES = "engines"

    fun load(context: Context): StudioWebSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val engines = prefs.getStringSet(ENGINES, null)
            ?.mapNotNull { stored -> StudioSearchEngine.entries.firstOrNull { it.name == stored } }
            ?.toSet()
            .orEmpty()
        return StudioWebSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            engines = engines.ifEmpty { setOf(StudioSearchEngine.BING) },
        )
    }

    fun save(context: Context, settings: StudioWebSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(ENABLED, settings.enabled)
            .putStringSet(ENGINES, settings.effectiveEngines.mapTo(linkedSetOf()) { it.name })
            .apply()
    }
}
