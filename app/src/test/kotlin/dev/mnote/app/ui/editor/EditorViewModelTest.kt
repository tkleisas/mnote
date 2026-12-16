@file:Suppress("LargeClass")

package dev.mnote.app.ui.editor

import android.graphics.Color
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.app.ui.editor.ink.LassoSelection
import dev.mnote.app.ui.editor.ink.PageBounds
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class EditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `load exposes the notebook title and first page`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Calculus",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )

        val viewModel = EditorViewModel(created.notebook.id, repository)

        val state = viewModel.state.value
        assertEquals(false, state.isLoading)
        assertEquals("Calculus", state.notebookTitle)
        val page = state.page
        assertNotNull(page)
        assertEquals(created.firstPage.id, page.id)
        assertNull(state.error)
    }

    @Test
    fun `saved strokes are appended to the page`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Geometry",
            PageSpec.A4_PORTRAIT,
            PageTemplate.GRID
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.saveStrokes(
            listOf(NewInkStroke(input = byteArrayOf(1, 2, 3), brush = BrushSpec()))
        )

        val page = viewModel.state.value.page
        assertNotNull(page)
        assertEquals(1, page.inkStrokes.size)
        assertEquals(0, page.inkStrokes.single().z)
    }

    @Test
    fun `pages can be added and selected`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Pages",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.addPage()

        val state = viewModel.state.value
        assertEquals(2, state.pages.size)
        assertEquals(1, state.page?.position)
        val addedPage = state.page
        assertNotNull(addedPage)
        assertNotEquals(created.firstPage.id, addedPage.id)

        viewModel.selectPage(created.firstPage.id)

        assertEquals(created.firstPage.id, viewModel.state.value.page?.id)
    }

    @Test
    fun `deleting the current page selects the previous page`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Delete page",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.addPage()
        val second = viewModel.state.value.page
        assertNotNull(second)

        viewModel.deletePage(second.id)

        assertEquals(1, viewModel.state.value.pages.size)
        assertEquals(created.firstPage.id, viewModel.state.value.page?.id)
        assertFalse(viewModel.state.value.canUndo)
    }

    @Test
    fun `duplicating a page selects the copy`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Duplicate page",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.duplicatePage(created.firstPage.id)

        val state = viewModel.state.value
        assertEquals(2, state.pages.size)
        assertEquals(created.firstPage.id, state.pages.first().id)
        assertNotEquals(created.firstPage.id, state.page?.id)
        assertEquals(1, state.page?.position)
    }

    @Test
    fun `pages can be reordered`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Reorder",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.addPage()
        val secondPage = viewModel.state.value.pages.last()

        viewModel.movePage(secondPage.id, 0)

        assertEquals(secondPage.id, viewModel.state.value.pages.first().id)
        assertEquals(0, viewModel.state.value.page?.position)
    }

    @Test
    fun `erasing removes the matching page strokes`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Erase",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val stroke = NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec())
        viewModel.saveStrokes(listOf(stroke))
        assertEquals(1, viewModel.state.value.page?.inkStrokes?.size)

        viewModel.eraseStrokes(listOf(byteArrayOf(1, 2, 3)))

        assertEquals(0, viewModel.state.value.page?.inkStrokes?.size)
    }

    @Test
    fun `drawing can be undone and redone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Undo",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.saveStrokes(
            listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
        )
        assertEquals(1, viewModel.state.value.page?.inkStrokes?.size)
        assertTrue(viewModel.state.value.canUndo)
        assertFalse(viewModel.state.value.canRedo)

        viewModel.undo()

        assertEquals(0, viewModel.state.value.page?.inkStrokes?.size)
        assertEquals(0, repository.getPage(created.firstPage.id)?.inkStrokes?.size)
        assertFalse(viewModel.state.value.canUndo)
        assertTrue(viewModel.state.value.canRedo)

        viewModel.redo()

        assertEquals(1, viewModel.state.value.page?.inkStrokes?.size)
        assertEquals(1, repository.getPage(created.firstPage.id)?.inkStrokes?.size)
        assertTrue(viewModel.state.value.canUndo)
        assertFalse(viewModel.state.value.canRedo)
    }

    @Test
    fun `moved strokes can be undone and redone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Move undo",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val originalInput = byteArrayOf(1, 2, 3)
        viewModel.saveStrokes(listOf(NewInkStroke(originalInput, BrushSpec())))
        val saved = repository.getPage(created.firstPage.id)?.inkStrokes?.single()
        assertNotNull(saved)

        viewModel.moveStrokes(mapOf(saved.id to byteArrayOf(9, 8, 7)))

        assertEquals(
            listOf<Byte>(9, 8, 7),
            viewModel.state.value.page?.inkStrokes?.single()?.input?.toList()
        )
        assertEquals(
            listOf<Byte>(9, 8, 7),
            repository.getPage(created.firstPage.id)?.inkStrokes?.single()?.input?.toList()
        )
        assertTrue(viewModel.state.value.canUndo)

        viewModel.undo()

        assertEquals(
            originalInput.toList(),
            viewModel.state.value.page?.inkStrokes?.single()?.input?.toList()
        )

        viewModel.redo()

        assertEquals(
            listOf<Byte>(9, 8, 7),
            viewModel.state.value.page?.inkStrokes?.single()?.input?.toList()
        )
    }

    @Test
    fun `erasing can be undone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Erase undo",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.saveStrokes(
            listOf(NewInkStroke(byteArrayOf(7, 8, 9), BrushSpec()))
        )

        viewModel.eraseStrokes(listOf(byteArrayOf(7, 8, 9)))
        assertEquals(0, viewModel.state.value.page?.inkStrokes?.size)

        viewModel.undo()

        val restored = viewModel.state.value.page?.inkStrokes.orEmpty()
        assertEquals(1, restored.size)
        assertEquals(1, repository.getPage(created.firstPage.id)?.inkStrokes?.size)
        assertEquals(listOf<Byte>(7, 8, 9), restored.single().input.toList())
    }

    @Test
    fun `selecting another page clears undo history`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "History scope",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.saveStrokes(
            listOf(NewInkStroke(byteArrayOf(1), BrushSpec()))
        )
        assertTrue(viewModel.state.value.canUndo)

        viewModel.addPage()

        assertFalse(viewModel.state.value.canUndo)
        assertFalse(viewModel.state.value.canRedo)
    }

    @Test
    fun `math blocks can be inserted edited moved and deleted`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Math",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val draft = MathBlockDraft(
            latex = "x^2",
            svg = "<svg width=\"100\" height=\"50\"></svg>",
            svgWidth = 100f,
            svgHeight = 50f
        )

        viewModel.insertMathBlock(draft)
        val inserted = viewModel.state.value.page?.mathBlocks?.single()
        assertNotNull(inserted)
        assertEquals("x^2", inserted.latex)

        viewModel.updateMathBlock(
            inserted,
            draft.copy(latex = "x^3", svgWidth = 120f)
        )
        assertEquals("x^3", viewModel.state.value.page?.mathBlocks?.single()?.latex)

        viewModel.moveMathBlock(inserted.id, 200f, 300f)
        assertEquals(200f, viewModel.state.value.page?.mathBlocks?.single()?.x)
        assertEquals(300f, viewModel.state.value.page?.mathBlocks?.single()?.y)

        viewModel.deleteMathBlock(inserted)
        assertTrue(viewModel.state.value.page?.mathBlocks.isNullOrEmpty())
        assertTrue(repository.getPage(created.firstPage.id)?.mathBlocks.isNullOrEmpty())
    }

    @Test
    fun `rotated strokes can be undone and redone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Rotate undo",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val originalInput = byteArrayOf(1, 2, 3)
        viewModel.saveStrokes(listOf(NewInkStroke(originalInput, BrushSpec())))
        val saved = repository.getPage(created.firstPage.id)?.inkStrokes?.single()
        assertNotNull(saved)

        viewModel.rotateStrokes(mapOf(saved.id to byteArrayOf(4, 5, 6)))

        assertEquals(
            listOf<Byte>(4, 5, 6),
            viewModel.state.value.page?.inkStrokes?.single()?.input?.toList()
        )
        assertTrue(viewModel.state.value.canUndo)

        viewModel.undo()

        assertEquals(
            originalInput.toList(),
            viewModel.state.value.page?.inkStrokes?.single()?.input?.toList()
        )

        viewModel.redo()

        assertEquals(
            listOf<Byte>(4, 5, 6),
            repository.getPage(created.firstPage.id)?.inkStrokes?.single()?.input?.toList()
        )
    }

    @Suppress("LongMethod")
    @Test
    fun `plot objects can be transformed and deleted with undo`() = runTest {
        val repository = FakeNotebookRepository()
        val now = Instant.EPOCH
        val notebook = Notebook(
            id = NotebookId("plot-notebook"),
            title = "Plots",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val plot = dev.mnote.core.model.PlotBlock(
            id = ItemId("plot-1"),
            z = 0,
            x = 10f,
            y = 20f,
            width = 180f,
            height = 100f,
            spec = dev.mnote.core.model.PlotSpec.Curve2D(
                expressionLatex = "x^2",
                xMin = 0.0,
                xMax = 2.0,
                series = listOf(
                    dev.mnote.core.model.PlotCurve2D(
                        label = "x^2",
                        points = listOf(
                            dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                            dev.mnote.core.model.PlotPoint2D(1.0, 1.0),
                            dev.mnote.core.model.PlotPoint2D(2.0, 4.0)
                        )
                    )
                )
            ),
            style = dev.mnote.core.model.PlotStyle(title = "Parabola"),
            createdAt = now
        )
        val page = Page(
            id = PageId("plot-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            plots = listOf(plot)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val loaded = requireNotNull(viewModel.state.value.page?.plots?.single())

        viewModel.movePlotBlock(loaded.id, 40f, 50f)
        assertEquals(40f, viewModel.state.value.page?.plots?.single()?.x)
        viewModel.resizePlotBlock(loaded.id, 40f, 50f, 120f, 80f)
        assertEquals(120f, viewModel.state.value.page?.plots?.single()?.width)
        viewModel.rotatePlotBlock(loaded.id, 45f)
        assertEquals(45f, viewModel.state.value.page?.plots?.single()?.rotationDegrees)

        viewModel.updatePlot(
            requireNotNull(viewModel.state.value.page?.plots?.single()).copy(
                style = dev.mnote.core.model.PlotStyle(title = "Styled")
            )
        )
        assertEquals("Styled", viewModel.state.value.page?.plots?.single()?.style?.title)
        viewModel.undo()
        assertEquals("Parabola", viewModel.state.value.page?.plots?.single()?.style?.title)
        viewModel.redo()
        assertEquals("Styled", viewModel.state.value.page?.plots?.single()?.style?.title)

        viewModel.deletePlotBlock(requireNotNull(viewModel.state.value.page?.plots?.single()))
        assertTrue(viewModel.state.value.page?.plots.isNullOrEmpty())
        viewModel.undo()
        val restored = requireNotNull(viewModel.state.value.page?.plots?.single())
        assertEquals(45f, restored.rotationDegrees)
        assertEquals(120f, restored.width)
        viewModel.redo()
        assertTrue(viewModel.state.value.page?.plots.isNullOrEmpty())

        viewModel.insertPlot(
            dev.mnote.core.model.NewPlotBlock(
                x = 10f,
                y = 10f,
                width = 100f,
                height = 80f,
                spec = loaded.spec
            )
        )
        assertEquals(1, viewModel.state.value.page?.plots?.size)
        assertTrue(viewModel.state.value.canUndo)

        val inserted = requireNotNull(viewModel.state.value.page?.plots?.single())
        viewModel.duplicatePlotBlock(inserted)
        assertEquals(2, viewModel.state.value.page?.plots?.size)
        viewModel.undo()
        assertEquals(1, viewModel.state.value.page?.plots?.size)
    }

    @Test
    fun `plot z-order actions are undoable`() = runTest {
        val repository = FakeNotebookRepository()
        val now = Instant.EPOCH
        val notebook = Notebook(
            id = NotebookId("z-notebook"),
            title = "Z",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val spec = dev.mnote.core.model.PlotSpec.Curve2D(
            expressionLatex = "x",
            xMin = 0.0,
            xMax = 1.0,
            series = listOf(
                dev.mnote.core.model.PlotCurve2D(
                    label = "x",
                    points = listOf(
                        dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                        dev.mnote.core.model.PlotPoint2D(1.0, 1.0)
                    )
                )
            )
        )
        val first = dev.mnote.core.model.PlotBlock(
            id = ItemId("plot-z-1"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 100f,
            height = 80f,
            spec = spec,
            style = dev.mnote.core.model.PlotStyle(),
            createdAt = now
        )
        val second = first.copy(id = ItemId("plot-z-2"), z = 1, x = 110f)
        val page = Page(
            id = PageId("z-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            plots = listOf(first, second)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val plotId = requireNotNull(viewModel.state.value.page?.plots?.first()).id

        viewModel.reorderPlot(plotId, toFront = true)
        assertEquals(1, viewModel.state.value.page?.plots?.first { it.id == plotId }?.z)
        viewModel.undo()
        assertEquals(0, viewModel.state.value.page?.plots?.first { it.id == plotId }?.z)
        viewModel.reorderPlot(plotId, toFront = false)
        assertEquals(0, viewModel.state.value.page?.plots?.first { it.id == plotId }?.z)
    }

    @Suppress("LongMethod")
    @Test
    fun `mixed selection uniform scaling is applied and undone`() = runTest {
        val repository = FakeNotebookRepository()
        val now = Instant.EPOCH
        val notebook = Notebook(
            id = NotebookId("scale-notebook"),
            title = "Scale",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val math = dev.mnote.core.model.MathBlock(
            id = ItemId("scale-math"),
            z = 0,
            x = 40f,
            y = 40f,
            width = 40f,
            height = 20f,
            latex = "x",
            svg = "<svg width=\"40\" height=\"20\"></svg>",
            svgWidth = 40f,
            svgHeight = 20f,
            createdAt = now
        )
        val image = ImageBlock(
            id = ItemId("scale-image"),
            z = 1,
            x = 120f,
            y = 100f,
            width = 40f,
            height = 20f,
            png = byteArrayOf(1, 2, 3),
            createdAt = now
        )
        val shape = dev.mnote.core.model.GeometryShape(
            id = ItemId("scale-shape"),
            z = 2,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(20f, 20f), ShapePoint(40f, 40f)),
            style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f),
            createdAt = now
        )
        val page = Page(
            id = PageId("scale-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            images = listOf(image),
            shapes = listOf(shape)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val loaded = requireNotNull(viewModel.state.value.page)
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(0f, 0f, 200f, 200f),
            mathIds = setOf(loaded.mathBlocks.single().id),
            imageIds = setOf(loaded.images.single().id),
            shapeIds = setOf(loaded.shapes.single().id)
        )

        viewModel.scaleSelection(selection, 2f)

        val scaled = requireNotNull(viewModel.state.value.page)
        assertEquals(80f, scaled.mathBlocks.single().width, 0.01f)
        assertEquals(40f, scaled.mathBlocks.single().height, 0.01f)
        assertEquals(80f, scaled.images.single().width, 0.01f)
        assertEquals(40f, scaled.images.single().height, 0.01f)
        assertEquals(-20f, scaled.mathBlocks.single().x, 0.01f)
        assertEquals(140f, scaled.images.single().x, 0.01f)
        assertEquals(-60f, scaled.shapes.single().points.first().x, 0.01f)
        assertEquals(-20f, scaled.shapes.single().points.last().x, 0.01f)

        viewModel.undo()
        val restored = requireNotNull(viewModel.state.value.page)
        assertEquals(40f, restored.mathBlocks.single().width, 0.01f)
        assertEquals(40f, restored.images.single().width, 0.01f)
        assertEquals(20f, restored.shapes.single().points.first().x, 0.01f)
    }

    @Suppress("LongMethod")
    @Test
    fun `mixed lasso transforms are applied and undone as one edit`() = runTest {
        val repository = FakeNotebookRepository()
        val now = Instant.EPOCH
        val notebook = Notebook(
            id = NotebookId("mixed-notebook"),
            title = "Mixed",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val math = dev.mnote.core.model.MathBlock(
            id = ItemId("math-1"),
            z = 1,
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
            id = ItemId("image-1"),
            z = 2,
            x = 130f,
            y = 30f,
            width = 20f,
            height = 20f,
            png = byteArrayOf(1, 2, 3),
            createdAt = now
        )
        val shape = dev.mnote.core.model.GeometryShape(
            id = ItemId("shape-1"),
            z = 3,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(10f, 10f), ShapePoint(40f, 40f)),
            style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f),
            createdAt = now
        )
        val page = Page(
            id = PageId("mixed-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            images = listOf(image),
            shapes = listOf(shape)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val loaded = requireNotNull(viewModel.state.value.page)
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(0f, 0f, 200f, 200f),
            mathIds = setOf(loaded.mathBlocks.single().id),
            imageIds = setOf(loaded.images.single().id),
            shapeIds = setOf(loaded.shapes.single().id)
        )

        viewModel.transformSelection(selection, dx = 0f, dy = 0f, degrees = 90f)

        val transformed = requireNotNull(viewModel.state.value.page)
        assertEquals(90f, transformed.mathBlocks.single().rotationDegrees)
        assertEquals(150f, transformed.mathBlocks.single().x, 0.01f)
        assertEquals(30f, transformed.mathBlocks.single().y, 0.01f)
        assertEquals(90f, transformed.images.single().rotationDegrees)
        assertEquals(150f, transformed.images.single().x, 0.01f)
        assertEquals(130f, transformed.images.single().y, 0.01f)
        assertEquals(90f, transformed.shapes.single().rotationDegrees, 0.01f)
        assertEquals(160f, transformed.shapes.single().points.first().x, 0.01f)
        assertEquals(10f, transformed.shapes.single().points.first().y, 0.01f)

        viewModel.undo()

        val restored = requireNotNull(viewModel.state.value.page)
        assertEquals(0f, restored.mathBlocks.single().rotationDegrees)
        assertEquals(20f, restored.mathBlocks.single().x, 0.01f)
        assertEquals(0f, restored.images.single().rotationDegrees)
        assertEquals(130f, restored.images.single().x, 0.01f)
        assertEquals(0f, restored.shapes.single().rotationDegrees, 0.01f)
        assertEquals(10f, restored.shapes.single().points.first().x, 0.01f)
    }

    @Test
    fun `images can be transformed and deleted with undo`() = runTest {
        val repository = FakeNotebookRepository()
        val notebook = Notebook(
            id = NotebookId("image-notebook"),
            title = "Images",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH
        )
        val image = ImageBlock(
            id = ItemId("image-1"),
            z = 0,
            x = 10f,
            y = 20f,
            width = 100f,
            height = 80f,
            png = byteArrayOf(1, 2, 3),
            createdAt = Instant.EPOCH
        )
        val page = Page(
            id = PageId("image-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            images = listOf(image)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val loaded = viewModel.state.value.page?.images?.single()
        assertNotNull(loaded)

        viewModel.moveImageBlock(loaded.id, 40f, 50f)
        assertEquals(40f, viewModel.state.value.page?.images?.single()?.x)
        assertEquals(50f, viewModel.state.value.page?.images?.single()?.y)

        viewModel.resizeImageBlock(loaded.id, 40f, 50f, 120f, 90f)
        assertEquals(120f, viewModel.state.value.page?.images?.single()?.width)

        viewModel.rotateImageBlock(loaded.id, 45f)
        assertEquals(45f, viewModel.state.value.page?.images?.single()?.rotationDegrees)

        viewModel.deleteImageBlock(
            requireNotNull(viewModel.state.value.page?.images?.single())
        )
        assertTrue(viewModel.state.value.page?.images.isNullOrEmpty())

        viewModel.undo()
        val restored = viewModel.state.value.page?.images?.single()
        assertNotNull(restored)
        assertEquals(45f, restored.rotationDegrees)
        assertEquals(120f, restored.width)

        viewModel.redo()
        assertTrue(viewModel.state.value.page?.images.isNullOrEmpty())
    }

    @Suppress("LongMethod")
    @Test
    fun `grouping and ungrouping a mixed selection is undoable`() = runTest {
        val repository = FakeNotebookRepository()
        val now = Instant.EPOCH
        val notebook = Notebook(
            id = NotebookId("group-notebook"),
            title = "Groups",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val math = dev.mnote.core.model.MathBlock(
            id = ItemId("math-group"),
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
            id = ItemId("image-group"),
            z = 1,
            x = 80f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = byteArrayOf(1, 2, 3),
            createdAt = now
        )
        val page = Page(
            id = PageId("group-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            images = listOf(image)
        )
        val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val loaded = requireNotNull(viewModel.state.value.page)
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(0f, 0f, 200f, 200f),
            mathIds = setOf(loaded.mathBlocks.single().id),
            imageIds = setOf(loaded.images.single().id)
        )

        val mathId = loaded.mathBlocks.single().id
        val imageId = loaded.images.single().id
        viewModel.groupSelection(selection)
        val groupId = viewModel.state.value.page?.groupIds?.get(mathId)
        assertNotNull(groupId)
        assertEquals(groupId, viewModel.state.value.page?.groupIds?.get(imageId))

        viewModel.undo()
        assertNull(viewModel.state.value.page?.groupIds?.get(mathId))
        assertNull(viewModel.state.value.page?.groupIds?.get(imageId))

        viewModel.redo()
        assertEquals(groupId, viewModel.state.value.page?.groupIds?.get(mathId))

        viewModel.ungroupSelection(selection)
        assertNull(viewModel.state.value.page?.groupIds?.get(mathId))
        assertNull(viewModel.state.value.page?.groupIds?.get(imageId))
    }

    @Test
    fun `math deletion and delete with source are undoable`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Math delete undo",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val draft = MathBlockDraft(
            latex = "x^2",
            svg = "<svg width=\"100\" height=\"50\"></svg>",
            svgWidth = 100f,
            svgHeight = 50f
        )

        viewModel.insertMathBlock(draft)
        val first = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        viewModel.deleteMathBlock(first)
        assertTrue(viewModel.state.value.page?.mathBlocks.isNullOrEmpty())
        viewModel.undo()
        assertEquals(1, viewModel.state.value.page?.mathBlocks?.size)
        viewModel.redo()
        assertTrue(viewModel.state.value.page?.mathBlocks.isNullOrEmpty())

        viewModel.insertMathBlock(draft)
        val second = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        viewModel.deleteFormulaWithSource(second)
        assertTrue(viewModel.state.value.page?.mathBlocks.isNullOrEmpty())
        viewModel.undo()
        assertEquals(1, viewModel.state.value.page?.mathBlocks?.size)
    }

    @Test
    fun `oversized math drafts are scaled down to fit the page`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Math",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.insertMathBlock(
            MathBlockDraft(
                latex = "\\begin{matrix}a\\\\b\\\\c\\end{matrix}",
                svg = "<svg width=\"1000\" height=\"5000\"></svg>",
                svgWidth = 1000f,
                svgHeight = 5000f
            )
        )

        val block = viewModel.state.value.page?.mathBlocks?.single()
        assertNotNull(block)
        assertTrue(block.width <= 0.8f * PageSpec.A4_PORTRAIT.widthPt)
        assertTrue(block.height <= 0.8f * PageSpec.A4_PORTRAIT.heightPt)
        assertEquals(1000f / 5000f, block.width / block.height, 0.001f)
    }

    @Test
    fun `math drafts without a usable viewport are ignored`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Math",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.insertMathBlock(
            MathBlockDraft(
                latex = "x^2",
                svg = "<svg></svg>",
                svgWidth = 0f,
                svgHeight = 0f
            )
        )

        assertTrue(viewModel.state.value.page?.mathBlocks.isNullOrEmpty())
    }

    @Test
    fun `geometry shapes and labels can be inserted updated and deleted`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Geometry",
            PageSpec.A4_PORTRAIT,
            PageTemplate.GRID
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val style = GeometryStyle(
            strokeColorArgb = 0xFF1A1A1A.toInt(),
            strokeWidthPt = 2.5f
        )

        viewModel.insertGeometryShape(
            NewGeometryShape(
                kind = GeometryKind.LINE,
                points = listOf(ShapePoint(10f, 10f), ShapePoint(100f, 10f)),
                style = style
            )
        )
        val line = viewModel.state.value.page?.shapes?.single()
        assertNotNull(line)
        assertEquals(GeometryKind.LINE, line.kind)
        assertEquals(1, repository.getPage(created.firstPage.id)?.shapes?.size)

        viewModel.updateGeometryShape(
            line.copy(points = listOf(ShapePoint(20f, 20f), ShapePoint(120f, 20f)))
        )
        assertEquals(20f, viewModel.state.value.page?.shapes?.single()?.points?.first()?.x)

        viewModel.insertGeometryLabel(ShapePoint(50f, 60f), "A")
        val label = viewModel.state.value.page?.shapes?.last()
        assertNotNull(label)
        assertEquals(GeometryKind.LABEL, label.kind)
        assertEquals("A", label.text)
        assertEquals(50f, label.points.single().x)

        viewModel.deleteGeometryShape(line)
        val remaining = viewModel.state.value.page?.shapes.orEmpty()
        assertEquals(1, remaining.size)
        assertEquals(GeometryKind.LABEL, remaining.single().kind)
        assertEquals(1, repository.getPage(created.firstPage.id)?.shapes?.size)
    }

    @Test
    fun `geometry edits participate in undo and redo`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Geometry",
            PageSpec.A4_PORTRAIT,
            PageTemplate.GRID
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val style = GeometryStyle(
            strokeColorArgb = 0xFF1A1A1A.toInt(),
            strokeWidthPt = 2.5f
        )

        viewModel.insertGeometryShape(
            NewGeometryShape(
                kind = GeometryKind.LINE,
                points = listOf(ShapePoint(10f, 10f), ShapePoint(100f, 10f)),
                style = style
            )
        )
        val inserted = viewModel.state.value.page?.shapes?.single()
        assertNotNull(inserted)
        assertTrue(viewModel.state.value.canUndo)

        viewModel.undo()
        assertTrue(viewModel.state.value.page?.shapes.isNullOrEmpty())
        viewModel.redo()
        assertEquals(inserted.id, viewModel.state.value.page?.shapes?.single()?.id)

        val moved = inserted.copy(
            points = listOf(ShapePoint(20f, 20f), ShapePoint(120f, 20f))
        )
        viewModel.updateGeometryShape(moved)
        assertEquals(moved, viewModel.state.value.page?.shapes?.single())
        viewModel.undo()
        assertEquals(inserted, viewModel.state.value.page?.shapes?.single())

        viewModel.deleteGeometryShape(inserted)
        assertTrue(viewModel.state.value.page?.shapes.isNullOrEmpty())
        viewModel.undo()
        assertEquals(inserted, viewModel.state.value.page?.shapes?.single())
    }

    @Test
    fun `erasing geometry shapes removes them and can be undone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Erase shape",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        val style = GeometryStyle(
            strokeColorArgb = 0xFF1A1A1A.toInt(),
            strokeWidthPt = 2f
        )
        viewModel.insertGeometryShape(
            NewGeometryShape(
                kind = GeometryKind.LINE,
                points = listOf(ShapePoint(10f, 10f), ShapePoint(100f, 10f)),
                style = style
            )
        )
        viewModel.insertGeometryShape(
            NewGeometryShape(
                kind = GeometryKind.CIRCLE,
                points = listOf(ShapePoint(200f, 200f), ShapePoint(240f, 200f)),
                style = style
            )
        )
        val first = requireNotNull(viewModel.state.value.page?.shapes?.first())

        viewModel.eraseGeometryShapes(setOf(first.id))

        assertEquals(1, viewModel.state.value.page?.shapes?.size)
        viewModel.undo()
        assertEquals(2, viewModel.state.value.page?.shapes?.size)
    }

    @Test
    fun `geometry snap and fill toggles update the editor state`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Geometry",
            PageSpec.A4_PORTRAIT,
            PageTemplate.GRID
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.setSnapEnabled(false)
        viewModel.setFillShapes(true)
        viewModel.setShowMeasurements(false)
        viewModel.setShowGuides(true)

        assertFalse(viewModel.state.value.snapEnabled)
        assertTrue(viewModel.state.value.fillShapes)
        assertFalse(viewModel.state.value.showMeasurements)
        assertTrue(viewModel.state.value.showGuides)
    }

    @Test
    fun `duplicating a shape offsets it and can be undone`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Geometry",
            PageSpec.A4_PORTRAIT,
            PageTemplate.GRID
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.insertGeometryShape(
            NewGeometryShape(
                kind = GeometryKind.LINE,
                points = listOf(ShapePoint(10f, 10f), ShapePoint(100f, 10f)),
                style = GeometryStyle(
                    strokeColorArgb = 0xFF1A1A1A.toInt(),
                    strokeWidthPt = 2f
                )
            )
        )
        val original = requireNotNull(viewModel.state.value.page?.shapes?.single())

        viewModel.duplicateGeometryShape(original)

        val shapes = viewModel.state.value.page?.shapes.orEmpty()
        assertEquals(2, shapes.size)
        assertEquals(original.points.first().x + 10f, shapes.last().points.first().x)
        viewModel.undo()
        assertEquals(1, viewModel.state.value.page?.shapes?.size)
    }

    @Test
    fun `speaker notes are saved to the current page`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Notes",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.saveNotes("Introduce the theorem\nWork through the proof")

        assertEquals(
            "Introduce the theorem\nWork through the proof",
            viewModel.state.value.page?.notes
        )
        assertEquals(
            "Introduce the theorem\nWork through the proof",
            repository.getPage(created.firstPage.id)?.notes
        )
    }

    @Test
    fun `tool, colour, and size selection are reflected in state`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook("Tools", PageSpec.A4_PORTRAIT, PageTemplate.DOTTED)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.selectTool(DrawingTool.PEN)
        viewModel.selectColor(0xFFFF0000.toInt())
        viewModel.selectSize(4f)

        assertEquals(DrawingTool.PEN, viewModel.state.value.tool)
        assertEquals(0xFFFF0000.toInt(), viewModel.state.value.inkColorArgb)
        assertEquals(4f, viewModel.state.value.inkSizePt)
    }

    @Test
    fun `choosing a colour while erasing returns to the last drawing tool`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook("Colours", PageSpec.A4_PORTRAIT, PageTemplate.DOTTED)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.selectTool(DrawingTool.HIGHLIGHTER)
        viewModel.selectTool(DrawingTool.ERASER)
        viewModel.selectColor(0xFF0000FF.toInt())

        assertEquals(DrawingTool.HIGHLIGHTER, viewModel.state.value.tool)
        assertEquals(0xFF0000FF.toInt(), viewModel.state.value.inkColorArgb)
    }

    @Test
    fun `choosing a size while erasing returns to the last drawing tool`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook("Sizes", PageSpec.A4_PORTRAIT, PageTemplate.DOTTED)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.selectTool(DrawingTool.PEN)
        viewModel.selectTool(DrawingTool.ERASER)
        viewModel.selectSize(4f)

        assertEquals(DrawingTool.PEN, viewModel.state.value.tool)
        assertEquals(4f, viewModel.state.value.inkSizePt)
    }

    @Test
    fun `missing notebooks surface a load error`() {
        val viewModel = EditorViewModel(NotebookId("missing"), FakeNotebookRepository())

        assertEquals(EditorError.LOAD_FAILED, viewModel.state.value.error)
        assertEquals(null, viewModel.state.value.page)
    }

    @Test
    fun `save failures are surfaced`() = runTest {
        val repository = FakeNotebookRepository().apply { failNextAppend = true }
        val created = repository.createNotebook(
            "Algebra",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        viewModel.saveStrokes(
            listOf(NewInkStroke(input = byteArrayOf(1), brush = BrushSpec()))
        )

        assertEquals(EditorError.SAVE_FAILED, viewModel.state.value.error)
        assertEquals(0, viewModel.state.value.page?.inkStrokes?.size)
    }
}
