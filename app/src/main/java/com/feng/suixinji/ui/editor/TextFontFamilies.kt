package com.feng.suixinji.ui.editor

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

/**
 * Fonts exposed by the editor are Android's documented generic families.
 *
 * Keeping this list deliberately small means every choice is backed by a real
 * system font family on every supported Android device. We do not show names
 * such as Google Sans or a vendor font when the application does not bundle
 * that font itself.
 */
internal data class TextFontOption(
    val id: String,
    val label: String,
    val composeFamily: FontFamily,
)

internal const val TEXT_FONT_SYSTEM = "sans-serif"
internal const val TEXT_FONT_SERIF = "serif"
internal const val TEXT_FONT_MONOSPACE = "monospace"

internal val TEXT_FONT_OPTIONS = listOf(
    TextFontOption(TEXT_FONT_SYSTEM, "系统无衬线", FontFamily.SansSerif),
    TextFontOption(TEXT_FONT_SERIF, "系统衬线", FontFamily.Serif),
    TextFontOption(TEXT_FONT_MONOSPACE, "系统等宽", FontFamily.Monospace),
)

internal fun normalizeTextFontFamily(id: String?): String = when (id) {
    TEXT_FONT_SERIF -> TEXT_FONT_SERIF
    TEXT_FONT_MONOSPACE -> TEXT_FONT_MONOSPACE
    else -> TEXT_FONT_SYSTEM
}

internal fun composeTextFontFamily(id: String?): FontFamily = when (normalizeTextFontFamily(id)) {
    TEXT_FONT_SERIF -> FontFamily.Serif
    TEXT_FONT_MONOSPACE -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

internal fun androidTextTypeface(
    id: String?,
    bold: Boolean = false,
    italic: Boolean = false,
): Typeface {
    val base = when (normalizeTextFontFamily(id)) {
        TEXT_FONT_SERIF -> Typeface.SERIF
        TEXT_FONT_MONOSPACE -> Typeface.MONOSPACE
        else -> Typeface.SANS_SERIF
    }
    val style = when {
        bold && italic -> Typeface.BOLD_ITALIC
        bold -> Typeface.BOLD
        italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    return Typeface.create(base, style)
}
