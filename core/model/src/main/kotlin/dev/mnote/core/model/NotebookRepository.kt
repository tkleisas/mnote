package dev.mnote.core.model

@Suppress("TooManyFunctions")
interface NotebookRepository {
    suspend fun createNotebook(title: String, spec: PageSpec, template: PageTemplate): NotebookWithFirstPage

    suspend fun listNotebooks(): List<NotebookSummary>

    suspend fun getNotebook(id: NotebookId): Notebook?

    suspend fun renameNotebook(id: NotebookId, title: String)

    suspend fun getPage(id: PageId): Page?

    suspend fun getFirstPage(notebookId: NotebookId): Page?

    suspend fun listPageSummaries(notebookId: NotebookId): List<PageSummary>

    suspend fun listPages(notebookId: NotebookId): List<Page>

    suspend fun addPage(notebookId: NotebookId): Page

    suspend fun duplicatePage(pageId: PageId): Page

    suspend fun deletePage(pageId: PageId)

    suspend fun movePage(pageId: PageId, newPosition: Int)

    suspend fun appendInkStrokes(pageId: PageId, strokes: List<NewInkStroke>): List<InkStroke>

    suspend fun restoreInkStrokes(pageId: PageId, strokes: List<InkStroke>)

    suspend fun updateInkStrokes(pageId: PageId, strokes: List<InkStroke>)

    suspend fun deleteInkStrokes(pageId: PageId, strokeIds: Set<ItemId>)

    suspend fun appendMathBlock(pageId: PageId, block: NewMathBlock): MathBlock

    suspend fun updateMathBlock(pageId: PageId, block: MathBlock)

    suspend fun updateMathBlockWithSource(pageId: PageId, block: MathBlock, sourceStrokes: List<InkStroke>) {
        updateMathBlock(pageId, block)
        updateInkStrokes(pageId, sourceStrokes)
    }

    suspend fun deleteMathBlock(pageId: PageId, blockId: ItemId)

    suspend fun restoreDerivedMathBlock(
        pageId: PageId,
        block: MathBlock,
        sourceStrokes: List<InkStroke>,
        insertSources: Boolean
    ): Unit = throw UnsupportedOperationException(
        "This repository does not support restoring derived math"
    )

    suspend fun deleteDerivedMathWithSource(pageId: PageId, blockId: ItemId, sourceIds: Set<ItemId>): Unit =
        throw UnsupportedOperationException(
            "This repository does not support deleting derived math with source"
        )

    suspend fun replaceInkStrokesWithMath(pageId: PageId, strokeIds: Set<ItemId>, block: NewMathBlock): MathBlock =
        throw UnsupportedOperationException(
            "This repository does not support replacing ink with math"
        )

    suspend fun replaceMathBlockWithInk(pageId: PageId, blockId: ItemId, strokes: List<InkStroke>): Unit =
        throw UnsupportedOperationException(
            "This repository does not support restoring math as ink"
        )

    suspend fun appendGeometryShape(pageId: PageId, shape: NewGeometryShape): GeometryShape

    suspend fun updateGeometryShape(pageId: PageId, shape: GeometryShape)

    suspend fun deleteGeometryShape(pageId: PageId, shapeId: ItemId)

    suspend fun groupPageItems(pageId: PageId, itemIds: Set<ItemId>): String =
        throw UnsupportedOperationException("This repository does not support groups")

    suspend fun updateItemGroups(pageId: PageId, groups: Map<ItemId, String?>): Unit =
        throw UnsupportedOperationException("This repository does not support groups")

    suspend fun updatePageItemZ(pageId: PageId, zByItem: Map<ItemId, Int>): Unit =
        throw UnsupportedOperationException("This repository does not support reordering")

    suspend fun updatePageObjects(pageId: PageId, updates: PageObjectUpdates): Unit =
        throw UnsupportedOperationException("This repository does not support mixed updates")

    suspend fun updatePageObjectMetadata(pageId: PageId, metadata: Map<ItemId, PageObjectMetadata>): Unit =
        throw UnsupportedOperationException("This repository does not support object metadata")

    suspend fun appendImageBlock(pageId: PageId, image: NewImageBlock): ImageBlock =
        throw UnsupportedOperationException("This repository does not support image edits")

    suspend fun updateImageBlock(pageId: PageId, image: ImageBlock): Unit =
        throw UnsupportedOperationException("This repository does not support image edits")

    suspend fun deleteImageBlock(pageId: PageId, imageId: ItemId): Unit =
        throw UnsupportedOperationException("This repository does not support image edits")

    suspend fun restoreImageBlock(pageId: PageId, image: ImageBlock): Unit =
        throw UnsupportedOperationException("This repository does not support image edits")

    suspend fun appendPlotBlock(pageId: PageId, plot: NewPlotBlock): PlotBlock =
        throw UnsupportedOperationException("This repository does not support plots")

    suspend fun updatePlotBlock(pageId: PageId, plot: PlotBlock): Unit =
        throw UnsupportedOperationException("This repository does not support plots")

    suspend fun deletePlotBlock(pageId: PageId, plotId: ItemId): Unit =
        throw UnsupportedOperationException("This repository does not support plots")

    suspend fun restorePlotBlock(pageId: PageId, plot: PlotBlock): Unit =
        throw UnsupportedOperationException("This repository does not support plots")

    suspend fun deleteGeometryShapes(pageId: PageId, shapeIds: Set<ItemId>)

    suspend fun restoreGeometryShapes(pageId: PageId, shapes: List<GeometryShape>)

    /**
     * Atomically replaces the ink and geometry rows of one page.
     * Used for composite undo/redo so a mid-operation failure cannot leave a
     * partially restored page.
     */
    suspend fun replacePageInkAndShapes(pageId: PageId, inkStrokes: List<InkStroke>, shapes: List<GeometryShape>)

    suspend fun replaceInkStrokesWithShape(
        pageId: PageId,
        strokeIds: Set<ItemId>,
        shape: NewGeometryShape
    ): GeometryShape

    suspend fun importNotebook(archive: NotebookArchive): NotebookWithFirstPage

    /**
     * Imports pages lazily so callers can stream an archive or render a PDF one
     * page at a time. The whole import remains one transaction.
     */
    suspend fun importNotebook(notebook: Notebook, pageCount: Int, loadPage: (Int) -> Page): NotebookWithFirstPage {
        require(pageCount > 0) { "A notebook must contain at least one page" }
        val pages = (0 until pageCount).map(loadPage)
        return importNotebook(NotebookArchive(notebook, pages))
    }

    suspend fun updatePageNotes(pageId: PageId, notes: String)

    /**
     * Migrates legacy inline image payloads to content-addressed assets and
     * removes unreferenced asset rows/files. Idempotent.
     */
    suspend fun maintainImageAssets() = Unit

    suspend fun deleteNotebook(id: NotebookId)
}
