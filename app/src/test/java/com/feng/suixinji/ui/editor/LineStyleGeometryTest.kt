package com.feng.suixinji.ui.editor

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineStyleGeometryTest {
    @Test
    fun dottedCenters_areRoundDotCentersWithEvenRhythmAndExactEndpoints() {
        val points = LineStyleGeometry.dottedCenters(5f, 12f, 105f, 12f, strokeWidth = 4f)

        assertEquals(5f, points.first().x, 0f)
        assertEquals(105f, points.last().x, 0f)
        assertTrue(points.size > 4)
        val gaps = points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
        gaps.forEach { assertEquals(gaps.first(), it, .001f) }
    }

    @Test
    fun dottedCenters_followAnArbitraryDiagonal() {
        val points = LineStyleGeometry.dottedCenters(10f, 20f, 70f, 100f, strokeWidth = 3f)

        points.forEach { point ->
            // (x-10, y-20) 应与方向 (60,80) 共线。
            val cross = (point.x - 10f) * 80f - (point.y - 20f) * 60f
            assertEquals(0f, cross, .01f)
        }
    }

    @Test
    fun wavyPoints_keepExactEndpointsAndOscillateAroundDiagonalAxis() {
        val points = LineStyleGeometry.wavyPoints(8f, 13f, 168f, 133f, strokeWidth = 5f)

        assertEquals(StyledLinePoint(8f, 13f), points.first())
        assertEquals(StyledLinePoint(168f, 133f), points.last())
        assertTrue(points.size >= 15)

        val dx = 160f
        val dy = 120f
        val length = hypot(dx, dy)
        val signedOffsets = points.drop(1).dropLast(1).map { point ->
            ((point.x - 8f) * -dy + (point.y - 13f) * dx) / length
        }
        assertTrue(signedOffsets.any { it > .5f })
        assertTrue(signedOffsets.any { it < -.5f })
    }

    @Test
    fun arrowHead_isSymmetricAndPointsAlongTrueEndDirection() {
        val head = requireNotNull(LineStyleGeometry.arrowHead(20f, 30f, 120f, 80f, 4f))
        val firstDistance = hypot(120f - head.first.x, 80f - head.first.y)
        val secondDistance = hypot(120f - head.second.x, 80f - head.second.y)
        assertEquals(firstDistance, secondDistance, .001f)

        val axisX = 100f
        val axisY = 50f
        val firstBackProjection = (120f - head.first.x) * axisX + (80f - head.first.y) * axisY
        val secondBackProjection = (120f - head.second.x) * axisX + (80f - head.second.y) * axisY
        assertTrue(firstBackProjection > 0f)
        assertTrue(secondBackProjection > 0f)
        assertTrue(abs(firstBackProjection - secondBackProjection) < .1f)
    }
}
