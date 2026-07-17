package com.feng.suixinji.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ElementLayerOrderTest {

    @Test
    fun toFront_movesSelectionAboveEveryUnselectedElement() {
        val elements = elements("a", "b", "c", "d")

        val result = reorderCanvasElementLayers(elements, setOf("b"), ElementLayerMove.ToFront)

        assertEquals(listOf("a", "c", "d", "b"), result.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), result.map { it.zIndex })
    }

    @Test
    fun forward_movesAContiguousSelectionExactlyOneLayer() {
        val elements = elements("a", "b", "c", "d")

        val result = reorderCanvasElementLayers(elements, setOf("b", "c"), ElementLayerMove.Forward)

        assertEquals(listOf("a", "d", "b", "c"), result.map { it.id })
    }

    @Test
    fun backward_movesAContiguousSelectionExactlyOneLayer() {
        val elements = elements("a", "b", "c", "d")

        val result = reorderCanvasElementLayers(elements, setOf("b", "c"), ElementLayerMove.Backward)

        assertEquals(listOf("b", "c", "a", "d"), result.map { it.id })
    }

    @Test
    fun toBack_preservesRelativeOrderInsideMultiSelection() {
        val elements = elements("a", "b", "c", "d")

        val result = reorderCanvasElementLayers(elements, setOf("b", "d"), ElementLayerMove.ToBack)

        assertEquals(listOf("b", "d", "a", "c"), result.map { it.id })
    }

    @Test
    fun impossibleMove_doesNotCreateAFalseDocumentChange() {
        val elements = elements("a", "b", "c")

        val result = reorderCanvasElementLayers(elements, setOf("c"), ElementLayerMove.Forward)

        assertSame(elements, result)
    }

    @Test
    fun documentOperation_onlyChangesPageContainingSelection() {
        val firstPage = PageV2(id = "first", elements = elements("a", "b", pageId = "first"))
        val secondElements = elements("c", "d", pageId = "second")
        val secondPage = PageV2(id = "second", elements = secondElements)
        val document = DocumentV2(pages = listOf(firstPage, secondPage))

        val result = reorderDocumentElementLayers(document, setOf("a"), ElementLayerMove.ToFront)

        assertEquals(listOf("b", "a"), result.pages[0].elements.map { it.id })
        assertSame(secondElements, result.pages[1].elements)
    }

    private fun elements(vararg ids: String, pageId: String = "page"): List<CanvasElement> =
        ids.mapIndexed { index, id ->
            TextElement(
                id = id,
                pageId = pageId,
                frame = UFrame(index * 10f, index * 10f, 100f, 40f),
                zIndex = index,
                text = id
            )
        }
}
