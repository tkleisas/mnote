package dev.mnote.app.ui.library

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class LibraryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `load exposes notebooks`() = runTest {
        val repository = FakeNotebookRepository()
        repository.createNotebook("Calculus", PageSpec.A4_PORTRAIT, PageTemplate.DOTTED)
        val viewModel = LibraryViewModel(repository)

        viewModel.load()

        val state = viewModel.state.value
        assertEquals(false, state.isLoading)
        assertEquals(1, state.notebooks.size)
        assertEquals("Calculus", state.notebooks.single().title)
        assertNull(state.error)
    }

    @Test
    fun `create notebook adds a summary and requests navigation`() {
        val viewModel = LibraryViewModel(FakeNotebookRepository())

        viewModel.createNotebook("  Geometry  ")

        val state = viewModel.state.value
        assertEquals(1, state.notebooks.size)
        assertEquals("Geometry", state.notebooks.single().title)
        assertNotNull(state.createdNotebookId)
        assertNull(state.error)
    }

    @Test
    fun `load failure is surfaced`() = runTest {
        val repository = FakeNotebookRepository().apply { failNextLoad = true }
        val viewModel = LibraryViewModel(repository)

        viewModel.load()

        assertEquals(LibraryError.LOAD_FAILED, viewModel.state.value.error)
        assertEquals(false, viewModel.state.value.isLoading)
    }

    @Test
    fun `create failure is surfaced`() {
        val repository = FakeNotebookRepository().apply { failNextCreate = true }
        val viewModel = LibraryViewModel(repository)

        viewModel.createNotebook("Algebra")

        assertEquals(LibraryError.CREATE_FAILED, viewModel.state.value.error)
        assertEquals(0, viewModel.state.value.notebooks.size)
    }
}
