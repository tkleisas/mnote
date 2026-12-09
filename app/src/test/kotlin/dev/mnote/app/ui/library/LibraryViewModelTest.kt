package dev.mnote.app.ui.library

import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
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
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())

        viewModel.load()

        val state = viewModel.state.value
        assertEquals(false, state.isLoading)
        assertEquals(1, state.notebooks.size)
        assertEquals("Calculus", state.notebooks.single().title)
        assertNull(state.error)
    }

    @Test
    fun `create notebook adds a summary and requests navigation`() {
        val viewModel = LibraryViewModel(FakeNotebookRepository(), FakeSettingsRepository())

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
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())

        viewModel.load()

        assertEquals(LibraryError.LOAD_FAILED, viewModel.state.value.error)
        assertEquals(false, viewModel.state.value.isLoading)
    }

    @Test
    fun `create failure is surfaced`() {
        val repository = FakeNotebookRepository().apply { failNextCreate = true }
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())

        viewModel.createNotebook("Algebra")

        assertEquals(LibraryError.CREATE_FAILED, viewModel.state.value.error)
        assertEquals(0, viewModel.state.value.notebooks.size)
    }

    @Test
    fun `deleting a notebook removes it from the library`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook("Delete me", PageSpec.A4_PORTRAIT, PageTemplate.BLANK)
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())
        viewModel.load()

        viewModel.deleteNotebook(created.notebook.id)

        assertEquals(0, viewModel.state.value.notebooks.size)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `delete failure is surfaced`() = runTest {
        val repository = FakeNotebookRepository().apply { failNextDelete = true }
        repository.createNotebook("Delete me", PageSpec.A4_PORTRAIT, PageTemplate.BLANK)
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())
        viewModel.load()

        viewModel.deleteNotebook(viewModel.state.value.notebooks.single().id)

        assertEquals(LibraryError.DELETE_FAILED, viewModel.state.value.error)
        assertEquals(1, viewModel.state.value.notebooks.size)
    }

    @Test
    fun `notebooks can be renamed`() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Old title",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository())
        viewModel.load()

        viewModel.renameNotebook(created.notebook.id, "  New title  ")

        assertEquals("New title", viewModel.state.value.notebooks.single().title)
        assertEquals("New title", repository.getNotebook(created.notebook.id)?.title)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `new notebooks use the configured page template`() {
        val repository = FakeNotebookRepository()
        val viewModel = LibraryViewModel(
            repository,
            FakeSettingsRepository(initialTemplate = PageTemplate.GRID)
        )

        viewModel.createNotebook("Grid notes")

        assertEquals(PageTemplate.GRID, repository.lastCreated?.firstPage?.background)
    }

    @Test
    fun `new notebooks use the configured page setup`() {
        val repository = FakeNotebookRepository()
        val setup = PageSetup(
            format = PageFormat.SLIDE_16_10,
            orientation = PageOrientation.LANDSCAPE
        )
        val viewModel = LibraryViewModel(repository, FakeSettingsRepository(setup))

        viewModel.createNotebook("Wide notes")

        assertEquals(setup.spec, repository.lastCreated?.firstPage?.spec)
    }
}
