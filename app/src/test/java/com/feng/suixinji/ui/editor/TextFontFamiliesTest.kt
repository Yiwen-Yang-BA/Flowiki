package com.feng.suixinji.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFontFamiliesTest {
    @Test
    fun onlyDocumentedGenericFamiliesAreExposed() {
        assertEquals(
            setOf(TEXT_FONT_SYSTEM, TEXT_FONT_SERIF, TEXT_FONT_MONOSPACE),
            TEXT_FONT_OPTIONS.map { it.id }.toSet(),
        )
        assertTrue(TEXT_FONT_OPTIONS.all { it.label.isNotBlank() })
    }

    @Test
    fun unknownOrMissingStoredFamilyFallsBackToSystemSans() {
        assertEquals(TEXT_FONT_SYSTEM, normalizeTextFontFamily(null))
        assertEquals(TEXT_FONT_SYSTEM, normalizeTextFontFamily("vendor-font-not-installed"))
        assertEquals(TEXT_FONT_SERIF, normalizeTextFontFamily(TEXT_FONT_SERIF))
        assertEquals(TEXT_FONT_MONOSPACE, normalizeTextFontFamily(TEXT_FONT_MONOSPACE))
    }
}
