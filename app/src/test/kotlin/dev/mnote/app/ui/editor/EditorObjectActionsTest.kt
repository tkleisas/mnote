package dev.mnote.app.ui.editor

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.app.ui.editor.ink.LassoSelection
import dev.mnote.app.ui.editor.ink.PageBounds
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class EditorObjectActionsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = Instant.EPOCH

    @Test
    fun duplicateSelectionCopiesEveryObjectKindAndUndoes() = runTest {
        val (viewModel, _) = createViewModel(withPlot = true)
        val page = requireNotNull(viewModel.state.value.page)
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(0f, 0f, 300f, 300f),
            mathIds = setOf(page.mathBlocks.single().id),
            imageIds = setOf(page.images.single().id),
            shapeIds = setOf(page.shapes.single().id),
            plotIds = setOf(page.plots.single().id)
        )

        viewModel.duplicateSelection(selection)

        val duplicated = requireNotNull(viewModel.state.value.page)
        assertEquals(2, duplicated.mathBlocks.size)
        assertEquals(2, duplicated.images.size)
        assertEquals(2, duplicated.shapes.size)
        assertEquals(2, duplicated.plots.size)

        viewModel.undo()
        val undone = requireNotNull(viewModel.state.value.page)
        assertEquals(1, undone.mathBlocks.size)
        assertEquals(1, undone.images.size)
        assertEquals(1, undone.shapes.size)
        assertEquals(1, undone.plots.size)

        viewModel.redo()
        assertEquals(2, viewModel.state.value.page?.plots?.size)
    }

    @Test
    fun lockHideOpacityAndShowHiddenAreUndoable() = runTest {
        val (viewModel, _) = createViewModel(withPlot = false)
        val page = requireNotNull(viewModel.state.value.page)
        val mathId = page.mathBlocks.single().id
        val imageId = page.images.single().id
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(0f, 0f, 300f, 300f),
            mathIds = setOf(mathId),
            imageIds = setOf(imageId)
        )

        viewModel.setSelectionLocked(selection, true)
        assertEquals(setOf(mathId, imageId), viewModel.state.value.page?.lockedIds)
        viewModel.undo()
        assertTrue(viewModel.state.value.page?.lockedIds.isNullOrEmpty())
        viewModel.redo()

        val lockedPage = requireNotNull(viewModel.state.value.page)
        viewModel.scaleSelection(selection, 2f)
        assertEquals(
            lockedPage.mathBlocks.single().width,
            viewModel.state.value.page?.mathBlocks?.single()?.width
        )
        viewModel.deleteSelection(selection)
        assertEquals(1, viewModel.state.value.page?.mathBlocks?.size)
        assertEquals(1, viewModel.state.value.page?.images?.size)

        viewModel.setSelectionOpacity(selection, 0.5f)
        assertEquals(0.5f, viewModel.state.value.page?.opacities?.get(mathId))
        assertEquals(0.5f, viewModel.state.value.page?.opacities?.get(imageId))

        viewModel.hideSelection(selection)
        assertEquals(setOf(mathId, imageId), viewModel.state.value.page?.hiddenIds)
        viewModel.showHiddenObjects()
        assertTrue(viewModel.state.value.page?.hiddenIds.isNullOrEmpty())
        assertEquals(0.5f, viewModel.state.value.page?.opacities?.get(mathId))
    }

    @Suppress("LongMethod")
    private suspend fun createViewModel(withPlot: Boolean): Pair<EditorViewModel, FakeNotebookRepository> {
        val repository = FakeNotebookRepository()
        val notebook = Notebook(
            id = NotebookId("actions-notebook"),
            title = "Actions",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val math = MathBlock(
            id = ItemId("source-math"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 40f,
            height = 20f,
            latex = "x",
            svg = "<svg width=\"40\" height=\"20\"></svg>",
            svgWidth = 40f,
            svgHeight = 20f,
            createdAt = now
        )
        val image = ImageBlock(
            id = ItemId("source-image"),
            z = 1,
            x = 100f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = byteArrayOf(1, 2, 3),
            createdAt = now
        )
        val shape = GeometryShape(
            id = ItemId("source-shape"),
            z = 2,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(10f, 10f), ShapePoint(40f, 40f)),
            style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f),
            createdAt = now
        )
        val plot = PlotBlock(
            id = ItemId("source-plot"),
            z = 3,
            x = 20f,
            y = 120f,
            width = 120f,
            height = 80f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "x",
                xMin = 0.0,
                xMax = 1.0,
                series = listOf(
                    PlotCurve2D(
                        "x",
                        listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0))
                    )
                )
            ),
            style = PlotStyle(),
            createdAt = now
        )
        val page = Page(
            id = PageId("actions-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            images = listOf(image),
            shapes = listOf(shape),
            plots = if (withPlot) listOf(plot) else emptyList()
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        return EditorViewModel(imported.notebook.id, repository) to repository
    }
}
