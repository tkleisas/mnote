package dev.mnote.app.ui.editor

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class EditorPageRaceTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `late stroke save does not update or enter the new page history`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)
        assertEquals(created.firstPage.id, viewModel.state.value.page?.id)

        repository.appendInkGate = CompletableDeferred()
        viewModel.saveStrokes(
            listOf(NewInkStroke(input = byteArrayOf(1, 2, 3), brush = BrushSpec()))
        )
        viewModel.selectPage(pageB.id)

        repository.appendInkGate?.complete(Unit)
        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertTrue(viewModel.state.value.page?.inkStrokes.orEmpty().isEmpty())
        assertFalse(viewModel.state.value.canUndo)

        val originalPage = repository.getPage(created.firstPage.id)
        assertNotNull(originalPage)
        assertEquals(1, originalPage.inkStrokes.size)
    }

    @Test
    fun `late erase does not update or enter the new page history`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Erase race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val originalStroke = repository.appendInkStrokes(
            created.firstPage.id,
            listOf(NewInkStroke(input = byteArrayOf(4, 5, 6), brush = BrushSpec()))
        ).single()
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)
        assertEquals(originalStroke.id, viewModel.state.value.page?.inkStrokes?.single()?.id)

        repository.deleteInkGate = CompletableDeferred()
        viewModel.eraseStrokes(listOf(originalStroke.input))
        viewModel.selectPage(pageB.id)

        repository.deleteInkGate?.complete(Unit)
        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertTrue(viewModel.state.value.page?.inkStrokes.orEmpty().isEmpty())
        assertFalse(viewModel.state.value.canUndo)

        val originalPage = repository.getPage(created.firstPage.id)
        assertNotNull(originalPage)
        assertTrue(originalPage.inkStrokes.isEmpty())
    }

    @Test
    fun `add completion cannot replace a newer page selection`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Add race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        repository.addPageGate = CompletableDeferred()
        viewModel.addPage()
        viewModel.selectPage(pageB.id)
        repository.addPageGate?.complete(Unit)

        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertEquals(3, viewModel.state.value.pages.size)
    }

    @Test
    fun `duplicate completion cannot replace a newer page selection`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Duplicate race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        repository.duplicatePageGate = CompletableDeferred()
        viewModel.duplicatePage(created.firstPage.id)
        viewModel.selectPage(pageB.id)
        repository.duplicatePageGate?.complete(Unit)

        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertEquals(3, viewModel.state.value.pages.size)
    }

    @Test
    fun `delete completion cannot replace a newer page selection`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Delete race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        repository.deletePageGate = CompletableDeferred()
        viewModel.deletePage(created.firstPage.id)
        viewModel.selectPage(pageB.id)
        repository.deletePageGate?.complete(Unit)

        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertEquals(1, viewModel.state.value.pages.size)
    }

    @Test
    fun `older load cannot replace a newer page selection`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Load race",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        repository.getNotebookGate = CompletableDeferred()

        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.selectPage(pageB.id)
        repository.getNotebookGate?.complete(Unit)

        assertEquals(pageB.id, viewModel.state.value.page?.id)
        assertNotEquals(created.firstPage.id, viewModel.state.value.page?.id)
    }

    @Test
    fun `rapid page additions are serialized`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Rapid add",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)

        repeat(3) { viewModel.addPage() }

        assertEquals(4, viewModel.state.value.pages.size)
        assertEquals(3, viewModel.state.value.page?.position)
    }

    @Test
    fun `interleaved add and delete requests remain consistent`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Add delete queue",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)

        repository.addPageGate = CompletableDeferred()
        viewModel.addPage()
        viewModel.deletePage(pageB.id)
        repository.addPageGate?.complete(Unit)

        assertEquals(2, viewModel.state.value.pages.size)
        assertNotEquals(pageB.id, viewModel.state.value.page?.id)
        assertNotEquals(created.firstPage.id, viewModel.state.value.page?.id)
    }

    @Test
    fun `A to B to A reselection is not lost while B is loading`() = runBlocking {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "A B A",
            PageSpec.A4_PORTRAIT,
            PageTemplate.DOTTED
        )
        val pageB = repository.addPage(created.notebook.id)
        val viewModel = EditorViewModel(created.notebook.id, repository)
        assertEquals(created.firstPage.id, viewModel.state.value.page?.id)

        repository.gatedPageId = pageB.id
        repository.getPageGate = CompletableDeferred()
        viewModel.selectPage(pageB.id)
        viewModel.selectPage(created.firstPage.id)
        repository.getPageGate?.complete(Unit)

        assertEquals(created.firstPage.id, viewModel.state.value.page?.id)
    }
}
