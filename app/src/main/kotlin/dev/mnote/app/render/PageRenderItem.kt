package dev.mnote.app.render

import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Page
import dev.mnote.core.model.PlotBlock

internal sealed interface PageRenderItem {
    val z: Int

    data class Image(override val z: Int, val block: ImageBlock) : PageRenderItem

    data class Ink(override val z: Int, val stroke: InkStroke) : PageRenderItem

    data class Shape(override val z: Int, val shape: GeometryShape) : PageRenderItem

    data class Math(override val z: Int, val block: MathBlock) : PageRenderItem

    data class Plot(override val z: Int, val block: PlotBlock) : PageRenderItem
}

/** One interleaved sequence for all page item kinds, ordered by stored z. */
internal fun pageRenderItems(page: Page): List<PageRenderItem> = buildList {
    page.images.forEach { add(PageRenderItem.Image(it.z, it)) }
    page.inkStrokes.forEach { add(PageRenderItem.Ink(it.z, it)) }
    page.shapes.forEach { add(PageRenderItem.Shape(it.z, it)) }
    page.mathBlocks.forEach { add(PageRenderItem.Math(it.z, it)) }
    page.plots.forEach { add(PageRenderItem.Plot(it.z, it)) }
}.sortedBy { it.z }
