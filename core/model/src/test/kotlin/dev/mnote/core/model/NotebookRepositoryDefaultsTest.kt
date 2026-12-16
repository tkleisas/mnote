package dev.mnote.core.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class NotebookRepositoryDefaultsTest {
    private val now = Instant.EPOCH
    private val pageId = PageId("page")
    private val itemId = ItemId("item")
    private val math = MathBlock(
        id = itemId,
        z = 0,
        x = 0f,
        y = 0f,
        width = 10f,
        height = 10f,
        latex = "x",
        svg = "<svg width=\"10\" height=\"10\"></svg>",
        svgWidth = 10f,
        svgHeight = 10f,
        createdAt = now
    )
    private val ink = InkStroke(
        id = ItemId("ink"),
        z = 0,
        input = byteArrayOf(1),
        brush = BrushSpec(),
        createdAt = now
    )
    private val notebook = Notebook(
        id = NotebookId("notebook"),
        title = "Test",
        pageSpec = PageSpec.A4_PORTRAIT,
        defaultTemplate = PageTemplate.BLANK,
        createdAt = now,
        updatedAt = now
    )
    private val page = Page(
        id = pageId,
        notebookId = notebook.id,
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.BLANK,
        notes = "",
        inkStrokes = emptyList()
    )

    @Test
    fun `unsupported defaults fail explicitly`() = runTest {
        val repository = StubRepository()

        assertFailsWith<UnsupportedOperationException> {
            repository.restoreDerivedMathBlock(pageId, math, listOf(ink), insertSources = false)
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.deleteDerivedMathWithSource(pageId, itemId, setOf(ink.id))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.replaceInkStrokesWithMath(
                pageId,
                setOf(ink.id),
                NewMathBlock(0f, 0f, 1f, 1f, "x", "<svg/>", 1f, 1f)
            )
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.replaceMathBlockWithInk(pageId, itemId, listOf(ink))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.groupPageItems(pageId, setOf(itemId))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updateItemGroups(pageId, mapOf(itemId to null))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updatePageItemZ(pageId, mapOf(itemId to 0))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updatePageObjects(pageId, PageObjectUpdates())
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updatePageObjectMetadata(pageId, mapOf(itemId to PageObjectMetadata()))
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updateImageBlock(pageId, image())
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.deleteImageBlock(pageId, itemId)
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.restoreImageBlock(pageId, image())
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.updatePlotBlock(pageId, plot())
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.deletePlotBlock(pageId, itemId)
        }
        assertFailsWith<UnsupportedOperationException> {
            repository.restorePlotBlock(pageId, plot())
        }
    }

    @Test
    fun `supported helper defaults delegate and validate`() = runTest {
        val repository = StubRepository()

        repository.updateMathBlockWithSource(pageId, math, listOf(ink))
        assertEquals(math, repository.updatedMath)
        assertEquals(listOf(ink), repository.updatedInk)

        repository.maintainImageAssets()

        val imported = repository.importNotebook(notebook, 1) { page }
        assertEquals(notebook.id, imported.notebook.id)
        assertFailsWith<IllegalArgumentException> {
            repository.importNotebook(notebook, 0) { page }
        }
    }

    private fun image() = ImageBlock(
        id = itemId,
        z = 0,
        x = 0f,
        y = 0f,
        width = 1f,
        height = 1f,
        png = byteArrayOf(1),
        createdAt = now
    )

    private fun plot() = PlotBlock(
        id = itemId,
        z = 0,
        x = 0f,
        y = 0f,
        width = 10f,
        height = 10f,
        spec = PlotSpec.Curve2D(
            expressionLatex = "x",
            xMin = 0.0,
            xMax = 1.0,
            series = listOf(
                PlotCurve2D("x", listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0)))
            )
        ),
        style = PlotStyle(),
        createdAt = now
    )

    private class StubRepository : NotebookRepository {
        var updatedMath: MathBlock? = null
        var updatedInk: List<InkStroke> = emptyList()

        override suspend fun createNotebook(
            title: String,
            spec: PageSpec,
            template: PageTemplate
        ): NotebookWithFirstPage = TODO()
        override suspend fun listNotebooks(): List<NotebookSummary> = TODO()
        override suspend fun getNotebook(id: NotebookId): Notebook? = TODO()
        override suspend fun renameNotebook(id: NotebookId, title: String): Unit = TODO()
        override suspend fun getPage(id: PageId): Page? = TODO()
        override suspend fun getFirstPage(notebookId: NotebookId): Page? = TODO()
        override suspend fun listPageSummaries(notebookId: NotebookId): List<PageSummary> = TODO()
        override suspend fun listPages(notebookId: NotebookId): List<Page> = TODO()
        override suspend fun addPage(notebookId: NotebookId): Page = TODO()
        override suspend fun duplicatePage(pageId: PageId): Page = TODO()
        override suspend fun deletePage(pageId: PageId): Unit = TODO()
        override suspend fun movePage(pageId: PageId, newPosition: Int): Unit = TODO()
        override suspend fun appendInkStrokes(pageId: PageId, strokes: List<NewInkStroke>): List<InkStroke> = TODO()
        override suspend fun restoreInkStrokes(pageId: PageId, strokes: List<InkStroke>): Unit = TODO()
        override suspend fun updateInkStrokes(pageId: PageId, strokes: List<InkStroke>) {
            updatedInk = strokes
        }
        override suspend fun deleteInkStrokes(pageId: PageId, strokeIds: Set<ItemId>): Unit = TODO()
        override suspend fun appendMathBlock(pageId: PageId, block: NewMathBlock): MathBlock = TODO()
        override suspend fun updateMathBlock(pageId: PageId, block: MathBlock) {
            updatedMath = block
        }
        override suspend fun deleteMathBlock(pageId: PageId, blockId: ItemId): Unit = TODO()
        override suspend fun appendGeometryShape(pageId: PageId, shape: NewGeometryShape): GeometryShape = TODO()
        override suspend fun updateGeometryShape(pageId: PageId, shape: GeometryShape): Unit = TODO()
        override suspend fun deleteGeometryShape(pageId: PageId, shapeId: ItemId): Unit = TODO()
        override suspend fun deleteGeometryShapes(pageId: PageId, shapeIds: Set<ItemId>): Unit = TODO()
        override suspend fun restoreGeometryShapes(pageId: PageId, shapes: List<GeometryShape>): Unit = TODO()
        override suspend fun replacePageInkAndShapes(
            pageId: PageId,
            inkStrokes: List<InkStroke>,
            shapes: List<GeometryShape>
        ): Unit = TODO()
        override suspend fun replaceInkStrokesWithShape(
            pageId: PageId,
            strokeIds: Set<ItemId>,
            shape: NewGeometryShape
        ): GeometryShape = TODO()
        override suspend fun importNotebook(archive: NotebookArchive): NotebookWithFirstPage =
            NotebookWithFirstPage(archive.notebook, archive.pages.first())
        override suspend fun updatePageNotes(pageId: PageId, notes: String): Unit = TODO()
        override suspend fun deleteNotebook(id: NotebookId): Unit = TODO()
    }
}
