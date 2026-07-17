package com.feng.suixinji.ui.editor

/**
 * Layer operations use the same bottom-to-top ordering as the canvas renderer.
 * Re-indexing after an operation prevents duplicate or ever-growing z values and makes the
 * persisted scene graph deterministic.
 */
enum class ElementLayerMove {
    ToFront,
    Forward,
    Backward,
    ToBack
}

internal fun reorderCanvasElementLayers(
    elements: List<CanvasElement>,
    selectedIds: Set<String>,
    move: ElementLayerMove
): List<CanvasElement> {
    if (elements.size < 2 || selectedIds.isEmpty()) return elements

    // Kotlin's sort is stable, so equal z-indices retain the scene graph's existing order.
    val ordered = elements.sortedBy { it.zIndex }.toMutableList()
    if (ordered.none { it.id in selectedIds } || ordered.all { it.id in selectedIds }) {
        return elements
    }
    val originalIds = ordered.map { it.id }

    when (move) {
        ElementLayerMove.ToFront -> {
            val selected = ordered.filter { it.id in selectedIds }
            ordered.removeAll { it.id in selectedIds }
            ordered.addAll(selected)
        }

        ElementLayerMove.Forward -> {
            // 跳到"最近的重叠元素"之上：与 z 序相邻但不重叠的元素交换在视觉上毫无变化，
            // 用户感知的"上移一层"是压过头顶那个真正挡住自己的元素。找不到重叠者再退回相邻交换。
            val selected = ordered.filter { it.id in selectedIds }
            val topIndex = ordered.indexOfLast { it.id in selectedIds }
            val targetIndex = (topIndex + 1..ordered.lastIndex).firstOrNull { index ->
                ordered[index].id !in selectedIds &&
                    selected.any { framesIntersect(it.frame, ordered[index].frame) }
            } ?: (topIndex + 1..ordered.lastIndex).firstOrNull { ordered[it].id !in selectedIds }
            if (targetIndex != null) {
                val target = ordered[targetIndex]
                ordered.removeAll { it.id in selectedIds }
                ordered.addAll(ordered.indexOfFirst { it.id == target.id } + 1, selected)
            }
        }

        ElementLayerMove.Backward -> {
            // 对称：压到"最近的重叠元素"之下
            val selected = ordered.filter { it.id in selectedIds }
            val bottomIndex = ordered.indexOfFirst { it.id in selectedIds }
            val targetIndex = (bottomIndex - 1 downTo 0).firstOrNull { index ->
                ordered[index].id !in selectedIds &&
                    selected.any { framesIntersect(it.frame, ordered[index].frame) }
            } ?: (bottomIndex - 1 downTo 0).firstOrNull { ordered[it].id !in selectedIds }
            if (targetIndex != null) {
                val target = ordered[targetIndex]
                ordered.removeAll { it.id in selectedIds }
                ordered.addAll(ordered.indexOfFirst { it.id == target.id }, selected)
            }
        }

        ElementLayerMove.ToBack -> {
            val selected = ordered.filter { it.id in selectedIds }
            ordered.removeAll { it.id in selectedIds }
            ordered.addAll(0, selected)
        }
    }

    if (ordered.map { it.id } == originalIds) return elements
    return ordered.mapIndexed { zIndex, element -> element.withZIndex(zIndex) }
}

internal fun reorderDocumentElementLayers(
    document: DocumentV2,
    selectedIds: Set<String>,
    move: ElementLayerMove
): DocumentV2 {
    if (selectedIds.isEmpty()) return document
    var changed = false
    val pages = document.pages.map { page ->
        val elements = reorderCanvasElementLayers(page.elements, selectedIds, move)
        if (elements !== page.elements) changed = true
        if (elements === page.elements) page else page.copy(elements = elements)
    }
    return if (changed) document.copy(pages = pages) else document
}

private fun framesIntersect(a: UFrame, b: UFrame): Boolean =
    a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

private fun CanvasElement.withZIndex(value: Int): CanvasElement = when (this) {
    is InkElement -> copy(zIndex = value)
    is TextElement -> copy(zIndex = value)
    is TableElement -> copy(zIndex = value)
    is FormulaElement -> copy(zIndex = value)
    is PlotElement -> copy(zIndex = value)
    is ImageElement -> copy(zIndex = value)
    is ImageCarouselElement -> copy(zIndex = value)
    is ShapeElement -> copy(zIndex = value)
    is StickyNoteElement -> copy(zIndex = value)
    is StickerElement -> copy(zIndex = value)
    is MaskingTapeElement -> copy(zIndex = value)
    is AttachmentElement -> copy(zIndex = value)
    is AudioMarkerElement -> copy(zIndex = value)
}
