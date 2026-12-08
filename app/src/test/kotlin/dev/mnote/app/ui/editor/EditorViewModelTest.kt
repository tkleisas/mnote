package dev.mnote.app.ui.editor

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
