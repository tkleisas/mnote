package dev.mnote.app.ui.editor

import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.NewMathBlock
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId

/**
 * Applies undo/redo edits to storage and to an in-memory page.
 *
 * Composite edits are restored with one repository transaction so a failure
 * cannot leave a half-applied page.
 */
internal class PageEditApplier(private val repository: NotebookRepository) {
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    suspend fun apply(pageId: PageId, edit: PageEdit, undo: Boolean, currentPage: Page?) {
        when (edit) {
            is PageEdit.Ink -> applyStrokeEdit(pageId, edit.edit, undo)

            is PageEdit.ShapeAdded -> if (undo) {
                repository.deleteGeometryShape(pageId, edit.shape.id)
            } else {
                repository.restoreGeometryShapes(pageId, listOf(edit.shape))
            }

            is PageEdit.ShapeRemoved -> if (undo) {
                repository.restoreGeometryShapes(pageId, listOf(edit.shape))
            } else {
                repository.deleteGeometryShape(pageId, edit.shape.id)
            }

            is PageEdit.ShapeUpdated -> repository.updateGeometryShape(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.ImageAdded -> if (undo) {
                repository.deleteImageBlock(pageId, edit.image.id)
            } else {
                repository.restoreImageBlock(pageId, edit.image)
            }

            is PageEdit.ImageRemoved -> if (undo) {
                repository.restoreImageBlock(pageId, edit.image)
            } else {
                repository.deleteImageBlock(pageId, edit.image.id)
            }

            is PageEdit.ImageUpdated -> repository.updateImageBlock(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.FormulaRemoved -> if (undo) {
                repository.restoreDerivedMathBlock(
                    pageId,
                    edit.block,
                    edit.sources,
                    insertSources = false
                )
            } else {
                repository.deleteMathBlock(pageId, edit.block.id)
            }

            is PageEdit.FormulaDeletedWithSource -> if (undo) {
                repository.restoreDerivedMathBlock(
                    pageId,
                    edit.block,
                    edit.sources,
                    insertSources = true
                )
            } else {
                repository.deleteDerivedMathWithSource(
                    pageId,
                    edit.block.id,
                    edit.sources.map { it.id }.toSet()
                )
            }

            is PageEdit.PlotAdded -> if (undo) {
                repository.deletePlotBlock(pageId, edit.plot.id)
            } else {
                repository.restorePlotBlock(pageId, edit.plot)
            }

            is PageEdit.PlotRemoved -> if (undo) {
                repository.restorePlotBlock(pageId, edit.plot)
            } else {
                repository.deletePlotBlock(pageId, edit.plot.id)
            }

            is PageEdit.PlotUpdated -> repository.updatePlotBlock(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.MathAdded -> if (undo) {
                repository.deleteMathBlock(pageId, edit.block.id)
            } else {
                repository.restoreDerivedMathBlock(
                    pageId,
                    edit.block,
                    emptyList(),
                    insertSources = false
                )
            }

            is PageEdit.MathUpdated -> repository.updateMathBlock(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.MetadataChanged -> repository.updatePageObjectMetadata(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.ZOrderChanged -> repository.updatePageItemZ(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.GroupsChanged -> repository.updateItemGroups(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.FormulaTransformed -> repository.updateMathBlockWithSource(
                pageId,
                if (undo) edit.before else edit.after,
                if (undo) edit.strokesBefore else edit.strokesAfter
            )

            is PageEdit.FormulaApproval -> if (undo) {
                repository.replaceMathBlockWithInk(
                    pageId,
                    edit.mathBlock.id,
                    edit.removedStrokes
                )
            } else {
                repository.replaceInkStrokesWithMath(
                    pageId,
                    edit.removedStrokes.map { it.id }.toSet(),
                    edit.mathBlock.toNewMathBlock()
                )
            }

            is PageEdit.Composite -> {
                if (currentPage?.id == pageId) {
                    val target = applyToPage(currentPage, edit, undo)
                    repository.replacePageInkAndShapes(
                        pageId,
                        target.inkStrokes,
                        target.shapes
                    )
                }
            }
        }
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun applyToPage(page: Page, edit: PageEdit, undo: Boolean): Page = when (edit) {
        is PageEdit.Ink -> page.copy(
            inkStrokes = applyEditToStrokes(page.inkStrokes, edit.edit, undo)
        )

        is PageEdit.ShapeAdded,
        is PageEdit.ShapeRemoved,
        is PageEdit.ShapeUpdated -> page.copy(
            shapes = applyEditToShapes(page.shapes, edit, undo)
        )

        is PageEdit.ImageAdded -> if (undo) {
            page.copy(images = page.images.filterNot { it.id == edit.image.id })
        } else {
            page.copy(
                images = (page.images + edit.image).distinctBy { it.id }.sortedBy { it.z }
            )
        }

        is PageEdit.ImageRemoved -> if (undo) {
            page.copy(
                images = (page.images + edit.image).distinctBy { it.id }.sortedBy { it.z }
            )
        } else {
            page.copy(images = page.images.filterNot { it.id == edit.image.id })
        }

        is PageEdit.ImageUpdated -> {
            val target = if (undo) edit.before else edit.after
            page.copy(
                images = page.images.map { if (it.id == target.id) target else it }
                    .sortedBy { it.z }
            )
        }

        is PageEdit.FormulaRemoved -> {
            val sourceIds = edit.sources.map { it.id }.toSet()
            if (undo) {
                page.copy(
                    inkStrokes = page.inkStrokes.filterNot { it.id in sourceIds },
                    mathBlocks = (page.mathBlocks + edit.block)
                        .distinctBy { it.id }
                        .sortedBy { it.z },
                    hiddenInkStrokes = (page.hiddenInkStrokes + edit.sources)
                        .distinctBy { it.id }
                        .sortedBy { it.z }
                )
            } else {
                page.copy(
                    inkStrokes = (page.inkStrokes + edit.sources)
                        .distinctBy { it.id }
                        .sortedBy { it.z },
                    mathBlocks = page.mathBlocks.filterNot { it.id == edit.block.id },
                    hiddenInkStrokes = page.hiddenInkStrokes.filterNot { it.id in sourceIds }
                )
            }
        }

        is PageEdit.FormulaDeletedWithSource -> {
            val sourceIds = edit.sources.map { it.id }.toSet()
            if (undo) {
                page.copy(
                    inkStrokes = page.inkStrokes.filterNot { it.id in sourceIds },
                    mathBlocks = (page.mathBlocks + edit.block)
                        .distinctBy { it.id }
                        .sortedBy { it.z },
                    hiddenInkStrokes = (page.hiddenInkStrokes + edit.sources)
                        .distinctBy { it.id }
                        .sortedBy { it.z }
                )
            } else {
                page.copy(
                    inkStrokes = page.inkStrokes.filterNot { it.id in sourceIds },
                    mathBlocks = page.mathBlocks.filterNot { it.id == edit.block.id },
                    hiddenInkStrokes = page.hiddenInkStrokes.filterNot { it.id in sourceIds }
                )
            }
        }

        is PageEdit.PlotAdded -> if (undo) {
            page.copy(plots = page.plots.filterNot { it.id == edit.plot.id })
        } else {
            page.copy(plots = (page.plots + edit.plot).distinctBy { it.id }.sortedBy { it.z })
        }

        is PageEdit.PlotRemoved -> if (undo) {
            page.copy(plots = (page.plots + edit.plot).distinctBy { it.id }.sortedBy { it.z })
        } else {
            page.copy(plots = page.plots.filterNot { it.id == edit.plot.id })
        }

        is PageEdit.PlotUpdated -> {
            val target = if (undo) edit.before else edit.after
            page.copy(
                plots = page.plots.map { if (it.id == target.id) target else it }
                    .sortedBy { it.z }
            )
        }

        is PageEdit.MathAdded -> if (undo) {
            page.copy(mathBlocks = page.mathBlocks.filterNot { it.id == edit.block.id })
        } else {
            page.copy(
                mathBlocks = (page.mathBlocks + edit.block)
                    .distinctBy { it.id }
                    .sortedBy { it.z }
            )
        }

        is PageEdit.MathUpdated -> {
            val target = if (undo) edit.before else edit.after
            page.copy(
                mathBlocks = page.mathBlocks.map {
                    if (it.id == target.id) target else it
                }.sortedBy { it.z }
            )
        }

        is PageEdit.MetadataChanged -> {
            val metadata = if (undo) edit.before else edit.after
            val locked = page.lockedIds.toMutableSet()
            val hidden = page.hiddenIds.toMutableSet()
            val opacities = page.opacities.toMutableMap()
            metadata.forEach { (id, meta) ->
                if (meta.locked) locked += id else locked -= id
                if (meta.hidden) hidden += id else hidden -= id
                if (meta.opacity < 1f) opacities[id] = meta.opacity else opacities.remove(id)
            }
            page.copy(lockedIds = locked, hiddenIds = hidden, opacities = opacities)
        }

        is PageEdit.ZOrderChanged -> {
            val zByItem = if (undo) edit.before else edit.after
            page.copy(
                inkStrokes = page.inkStrokes.map { stroke ->
                    stroke.copy(z = zByItem[stroke.id] ?: stroke.z)
                },
                mathBlocks = page.mathBlocks.map { block ->
                    block.copy(z = zByItem[block.id] ?: block.z)
                },
                shapes = page.shapes.map { shape ->
                    shape.copy(z = zByItem[shape.id] ?: shape.z)
                },
                images = page.images.map { image ->
                    image.copy(z = zByItem[image.id] ?: image.z)
                },
                plots = page.plots.map { plot ->
                    plot.copy(z = zByItem[plot.id] ?: plot.z)
                }
            )
        }

        is PageEdit.GroupsChanged -> {
            val groups = if (undo) edit.before else edit.after
            val updated = page.groupIds.toMutableMap()
            groups.forEach { (id, groupId) ->
                if (groupId == null) updated.remove(id) else updated[id] = groupId
            }
            page.copy(groupIds = updated)
        }

        is PageEdit.FormulaTransformed -> {
            val targetBlock = if (undo) edit.before else edit.after
            val targetStrokes = if (undo) edit.strokesBefore else edit.strokesAfter
            page.copy(
                mathBlocks = page.mathBlocks.map {
                    if (it.id == targetBlock.id) targetBlock else it
                }.sortedBy { it.z },
                hiddenInkStrokes = page.hiddenInkStrokes.map {
                    targetStrokes.firstOrNull { stroke -> stroke.id == it.id } ?: it
                },
                inkStrokes = page.inkStrokes.map {
                    targetStrokes.firstOrNull { stroke -> stroke.id == it.id } ?: it
                }
            )
        }

        is PageEdit.FormulaApproval -> if (undo) {
            val sourceIds = edit.removedStrokes.map { it.id }.toSet()
            page.copy(
                inkStrokes = (page.inkStrokes + edit.removedStrokes)
                    .distinctBy { it.id }
                    .sortedBy { it.z },
                mathBlocks = page.mathBlocks.filterNot { it.id == edit.mathBlock.id },
                hiddenInkStrokes = page.hiddenInkStrokes.filterNot { it.id in sourceIds }
            )
        } else {
            val sourceIds = edit.removedStrokes.map { it.id }.toSet()
            page.copy(
                inkStrokes = page.inkStrokes.filterNot { it.id in sourceIds },
                mathBlocks = (page.mathBlocks + edit.mathBlock)
                    .distinctBy { it.id }
                    .sortedBy { it.z },
                hiddenInkStrokes = (page.hiddenInkStrokes + edit.removedStrokes)
                    .distinctBy { it.id }
                    .sortedBy { it.z }
            )
        }

        is PageEdit.Composite -> {
            val edits = if (undo) edit.edits.asReversed() else edit.edits
            edits.fold(page) { current, child ->
                applyToPage(current, child, undo)
            }
        }
    }

    private suspend fun applyStrokeEdit(pageId: PageId, edit: StrokeEdit, undo: Boolean) {
        val ids = edit.strokes.map { it.id }.toSet()
        when (edit) {
            is StrokeEdit.Added -> if (undo) {
                repository.deleteInkStrokes(pageId, ids)
            } else {
                repository.restoreInkStrokes(pageId, edit.strokes)
            }

            is StrokeEdit.Removed -> if (undo) {
                repository.restoreInkStrokes(pageId, edit.strokes)
            } else {
                repository.deleteInkStrokes(pageId, ids)
            }

            is StrokeEdit.Transformed -> repository.updateInkStrokes(
                pageId,
                if (undo) edit.before else edit.after
            )
        }
    }

    private fun applyEditToShapes(shapes: List<GeometryShape>, edit: PageEdit, undo: Boolean): List<GeometryShape> =
        when (edit) {
            is PageEdit.ShapeAdded -> if (undo) {
                shapes.filterNot { it.id == edit.shape.id }
            } else {
                (shapes + edit.shape).distinctBy { it.id }.sortedBy { it.z }
            }

            is PageEdit.ShapeRemoved -> if (undo) {
                (shapes + edit.shape).distinctBy { it.id }.sortedBy { it.z }
            } else {
                shapes.filterNot { it.id == edit.shape.id }
            }

            is PageEdit.ShapeUpdated -> {
                val target = if (undo) edit.before else edit.after
                shapes.map { if (it.id == target.id) target else it }.sortedBy { it.z }
            }

            is PageEdit.Composite -> {
                val edits = if (undo) edit.edits.asReversed() else edit.edits
                edits.fold(shapes) { current, child ->
                    applyEditToShapes(current, child, undo)
                }
            }

            is PageEdit.Ink,
            is PageEdit.FormulaApproval,
            is PageEdit.FormulaTransformed,
            is PageEdit.ImageAdded,
            is PageEdit.ImageRemoved,
            is PageEdit.ImageUpdated,
            is PageEdit.MathAdded,
            is PageEdit.MathUpdated,
            is PageEdit.MetadataChanged,
            is PageEdit.PlotAdded,
            is PageEdit.PlotRemoved,
            is PageEdit.PlotUpdated,
            is PageEdit.ZOrderChanged,
            is PageEdit.GroupsChanged,
            is PageEdit.FormulaRemoved,
            is PageEdit.FormulaDeletedWithSource -> shapes
        }

    private fun applyEditToStrokes(strokes: List<InkStroke>, edit: StrokeEdit, undo: Boolean): List<InkStroke> {
        val ids = edit.strokes.map { it.id }.toSet()
        return when (edit) {
            is StrokeEdit.Added -> if (undo) {
                strokes.filterNot { it.id in ids }
            } else {
                (strokes + edit.strokes).distinctBy { it.id }.sortedBy { it.z }
            }

            is StrokeEdit.Removed -> if (undo) {
                (strokes + edit.strokes).distinctBy { it.id }.sortedBy { it.z }
            } else {
                strokes.filterNot { it.id in ids }
            }

            is StrokeEdit.Transformed -> {
                val target = (if (undo) edit.before else edit.after).associateBy { it.id }
                strokes.map { target[it.id] ?: it }.sortedBy { it.z }
            }
        }
    }
}

private fun dev.mnote.core.model.MathBlock.toNewMathBlock(): NewMathBlock = NewMathBlock(
    x = x,
    y = y,
    width = width,
    height = height,
    latex = latex,
    svg = svg,
    svgWidth = svgWidth,
    svgHeight = svgHeight,
    rotationDegrees = rotationDegrees,
    sourceMathId = sourceMathId,
    sourceRevision = sourceRevision,
    kernelOperation = kernelOperation
)
