package dev.mnote.app.ui.editor

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
}
