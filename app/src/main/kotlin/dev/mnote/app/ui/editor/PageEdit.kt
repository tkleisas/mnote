package dev.mnote.app.ui.editor

import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PageObjectMetadata
import dev.mnote.core.model.PlotBlock

internal sealed interface PageEdit {
    data class Ink(val edit: StrokeEdit) : PageEdit

    data class ShapeAdded(val shape: GeometryShape) : PageEdit

    data class ShapeRemoved(val shape: GeometryShape) : PageEdit

    data class ShapeUpdated(val before: GeometryShape, val after: GeometryShape) : PageEdit

    data class ImageAdded(val image: ImageBlock) : PageEdit

    data class ImageRemoved(val image: ImageBlock) : PageEdit

    data class ImageUpdated(val before: ImageBlock, val after: ImageBlock) : PageEdit

    data class MathAdded(val block: MathBlock) : PageEdit

    data class MathUpdated(val before: MathBlock, val after: MathBlock) : PageEdit

    data class MetadataChanged(
        val before: Map<ItemId, PageObjectMetadata>,
        val after: Map<ItemId, PageObjectMetadata>
    ) : PageEdit

    data class PlotAdded(val plot: PlotBlock) : PageEdit

    data class PlotRemoved(val plot: PlotBlock) : PageEdit

    data class PlotUpdated(val before: PlotBlock, val after: PlotBlock) : PageEdit

    data class ZOrderChanged(val before: Map<ItemId, Int>, val after: Map<ItemId, Int>) : PageEdit

    data class GroupsChanged(val before: Map<ItemId, String?>, val after: Map<ItemId, String?>) : PageEdit

    data class FormulaApproval(val removedStrokes: List<InkStroke>, val mathBlock: MathBlock) : PageEdit

    data class FormulaRemoved(val block: MathBlock, val sources: List<InkStroke>) : PageEdit

    data class FormulaDeletedWithSource(val block: MathBlock, val sources: List<InkStroke>) : PageEdit

    data class FormulaTransformed(
        val before: MathBlock,
        val after: MathBlock,
        val strokesBefore: List<InkStroke>,
        val strokesAfter: List<InkStroke>
    ) : PageEdit

    data class Composite(val edits: List<PageEdit>) : PageEdit {
        init {
            require(edits.isNotEmpty()) { "A composite edit needs at least one child" }
        }
    }
}
