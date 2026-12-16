@file:Suppress("LongMethod", "ReturnCount")

package dev.mnote.app.ui.editor.ink

import androidx.ink.strokes.Stroke
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageObjectAdapters

internal fun buildGroupSelection(page: Page, strokes: List<Stroke>, groupId: String): LassoSelection? {
    val memberIds = page.groupIds.filterValues { it == groupId }.keys - page.hiddenIds
    if (memberIds.isEmpty()) return null
    val indices = page.inkStrokes.withIndex()
        .filter { (_, stroke) -> stroke.id in memberIds }
        .map { it.index }
        .toSet()
    val mathIds = page.mathBlocks.filter { it.id in memberIds }.map { it.id }.toSet()
    val imageIds = page.images.filter { it.id in memberIds }.map { it.id }.toSet()
    val shapeIds = page.shapes.filter { it.id in memberIds }.map { it.id }.toSet()
    val plotIds = page.plots.filter { it.id in memberIds }.map { it.id }.toSet()
    val points = buildList {
        indices.forEach { index ->
            strokes.getOrNull(index)?.let { addAll(it.pagePoints()) }
        }
        page.mathBlocks.filter { it.id in mathIds }.forEach { block ->
            addAll(PageObjectAdapters.envelope(block).placement.selectionPoints())
        }
        page.images.filter { it.id in imageIds }.forEach { image ->
            addAll(PageObjectAdapters.envelope(image).placement.selectionPoints())
        }
        page.shapes.filter { it.id in shapeIds }.forEach { shape ->
            addAll(PageObjectAdapters.envelope(shape).placement.selectionPoints())
        }
        page.plots.filter { it.id in plotIds }.forEach { plot ->
            addAll(PageObjectAdapters.envelope(plot).placement.selectionPoints())
        }
    }
    val bounds = LassoGeometry.bounds(points) ?: return null
    return LassoSelection(
        indices = indices,
        bounds = bounds,
        mathIds = mathIds,
        imageIds = imageIds,
        shapeIds = shapeIds,
        plotIds = plotIds
    )
}
