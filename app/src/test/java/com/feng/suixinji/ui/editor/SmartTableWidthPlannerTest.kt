package com.feng.suixinji.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTableWidthPlannerTest {
    @Test
    fun fittingColumnsUseViewportWithoutScrolling() {
        val profiles = listOf(
            MarkdownColumnProfile(80, 120, 240, 1f),
            MarkdownColumnProfile(100, 260, 420, 1.5f),
        )
        val plan = SmartTableWidthPlanner.allocate(profiles, viewportPx = 600, quantumPx = 8)

        assertFalse(plan.horizontalScroll)
        assertEquals(600, plan.widthsPx.sum())
        assertTrue(plan.widthsPx[1] > plan.widthsPx[0])
    }

    @Test
    fun narrowSixColumnTableKeepsReadableMinimumAndScrolls() {
        val profiles = List(6) { MarkdownColumnProfile(96, 140, 240, 1f) }
        val plan = SmartTableWidthPlanner.allocate(profiles, viewportPx = 360, quantumPx = 8)

        assertTrue(plan.horizontalScroll)
        assertTrue(plan.widthsPx.all { it >= 96 })
    }

    @Test
    fun semanticClassifierRecognizesCompactAndLongContent() {
        assertEquals(MarkdownCellKind.Number, SmartTableWidthPlanner.classify("日期", "2026-07-15"))
        assertEquals(MarkdownCellKind.Url, SmartTableWidthPlanner.classify("链接", "https://example.com/a/b"))
        assertEquals(MarkdownCellKind.Cjk, SmartTableWidthPlanner.classify("说明", "中文标点不能挤到错误位置"))
        assertEquals(MarkdownCellKind.Code, SmartTableWidthPlanner.classify("代码", "a.b()", codeStyled = true))
    }

    @Test
    fun urlBreakHintsNeverChangeOriginalText() {
        val original = "https://example.com/reallyLongIdentifierWithHTTP2Parser?q=家庭👨‍👩‍👧‍👦"
        val hinted = SmartTableWidthPlanner.withSafeBreakHints(original, MarkdownCellKind.Url)

        assertEquals(original, hinted.replace("\u200B", ""))
        assertTrue(hinted.contains('\u200B'))
        assertFalse(hinted.contains("‍\u200B"))
    }
}
