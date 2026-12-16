package dev.mnote.app.ui.editor

import dev.mnote.app.kernel.KernelService
import dev.mnote.app.kernel.detectKernelVariable
import dev.mnote.app.kernel.isStaleKernelResult
import dev.mnote.app.kernel.kernelOperationFromName
import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.kernel.KernelCapabilities
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.MathKernel
import dev.mnote.core.kernel.MockMathKernel
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class EditorKernelResultTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun kernelOperationCreatesDerivedResultWithProvenanceAndUndo() = runTest {
        val kernel = FixedLatexKernel("2x")
        val (viewModel, repository) = createViewModel(kernel = kernel)
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())

        viewModel.requestKernelOperation(source, KernelOperation.DIFFERENTIATE)

        val pending = assertNotNull(viewModel.state.value.pendingKernelResult)
        assertEquals(source.id, pending.sourceMathId)
        assertEquals("x^2", pending.sourceRevision)
        assertEquals(KernelOperation.DIFFERENTIATE, pending.operation)
        assertEquals("2x", pending.latex)
        assertFalse(viewModel.state.value.kernelOperationRunning)

        viewModel.applyKernelResult(
            pending,
            MathBlockDraft(
                latex = "2x",
                svg = "<svg width=\"80\" height=\"40\"></svg>",
                svgWidth = 80f,
                svgHeight = 40f
            )
        )

        val page = requireNotNull(viewModel.state.value.page)
        assertEquals(2, page.mathBlocks.size)
        val result = page.mathBlocks.first { it.id != source.id }
        assertEquals("2x", result.latex)
        assertEquals(source.id, result.sourceMathId)
        assertEquals("x^2", result.sourceRevision)
        assertEquals("DIFFERENTIATE", result.kernelOperation)
        assertTrue(result.y > source.y)
        assertEquals(2, repository.getPage(page.id)?.mathBlocks?.size)
        assertNull(viewModel.state.value.pendingKernelResult)

        viewModel.undo()
        val undone = requireNotNull(viewModel.state.value.page)
        assertEquals(1, undone.mathBlocks.size)
        assertEquals(source.id, undone.mathBlocks.single().id)
        viewModel.redo()
        val redone = requireNotNull(viewModel.state.value.page)
        assertEquals(2, redone.mathBlocks.size)
        assertEquals(source.id, redone.mathBlocks.first { it.id != source.id }.sourceMathId)
    }

    @Test
    fun disabledKernelReturnsUnavailableWithoutConstructingRuntime() = runTest {
        var factoryCalls = 0
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Kernel off",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val settings = FakeSettingsRepository(initialKernel = KernelSettings())
        val service = KernelService(
            kernelFactory = {
                factoryCalls++
                MockMathKernel(id = "fake")
            },
            dispatcher = Dispatchers.Unconfined
        )
        val viewModel = EditorViewModel(
            created.notebook.id,
            repository,
            settingsRepository = settings,
            kernelService = service
        )
        viewModel.insertMathBlock(draft("x^2"))
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())

        viewModel.requestKernelOperation(source, KernelOperation.SIMPLIFY)

        assertEquals(EditorError.KERNEL_UNAVAILABLE, viewModel.state.value.error)
        assertNull(viewModel.state.value.pendingKernelResult)
        assertFalse(viewModel.state.value.kernelOperationRunning)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun staleResultDetectsSourceChangeAndRecomputeIsUndoable() = runTest {
        val kernel = FixedLatexKernel("x+1")
        val (viewModel, _) = createViewModel(kernel = kernel)
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        viewModel.requestKernelOperation(source, KernelOperation.SIMPLIFY)
        val firstPending = assertNotNull(viewModel.state.value.pendingKernelResult)
        viewModel.applyKernelResult(firstPending, draft("x+1", width = 120f))
        val result = requireNotNull(
            viewModel.state.value.page?.mathBlocks?.firstOrNull { it.id != source.id }
        )
        assertFalse(result.isStaleKernelResult(requireNotNull(viewModel.state.value.page)))

        viewModel.updateMathBlock(
            source,
            draft("x^3", width = 100f)
        )
        val changedPage = requireNotNull(viewModel.state.value.page)
        val changedSource = changedPage.mathBlocks.first { it.id == source.id }
        val staleResult = changedPage.mathBlocks.first { it.id == result.id }
        assertTrue(staleResult.isStaleKernelResult(changedPage))
        assertEquals("x^2", staleResult.sourceRevision)

        kernel.latex = "x^2+1"
        viewModel.recomputeKernelResult(staleResult)
        val pending = assertNotNull(viewModel.state.value.pendingKernelResult)
        assertEquals(result.id, pending.targetResultId)
        assertEquals("x^3", pending.sourceRevision)
        val originalCenterX = result.x + result.width / 2f
        val originalCenterY = result.y + result.height / 2f
        viewModel.applyKernelResult(pending, draft("x^2+1", width = 160f, height = 60f))

        val updatedPage = requireNotNull(viewModel.state.value.page)
        val updated = updatedPage.mathBlocks.first { it.id == result.id }
        assertEquals("x^2+1", updated.latex)
        assertEquals(changedSource.id, updated.sourceMathId)
        assertEquals("x^3", updated.sourceRevision)
        assertEquals("SIMPLIFY", updated.kernelOperation)
        assertEquals(originalCenterX, updated.x + updated.width / 2f, 0.01f)
        assertEquals(originalCenterY, updated.y + updated.height / 2f, 0.01f)
        assertFalse(updated.isStaleKernelResult(updatedPage))

        viewModel.undo()
        val undone = requireNotNull(viewModel.state.value.page)
            .mathBlocks.first { it.id == result.id }
        assertEquals("x+1", undone.latex)
        assertEquals("x^2", undone.sourceRevision)
        viewModel.redo()
        val redone = requireNotNull(viewModel.state.value.page)
            .mathBlocks.first { it.id == result.id }
        assertEquals("x^2+1", redone.latex)
        assertEquals("x^3", redone.sourceRevision)
    }

    @Test
    fun staleDetectionAndVariableSelectionHelpersHandleEdgeCases() {
        val now = Instant.EPOCH
        val source = MathBlock(
            id = dev.mnote.core.model.ItemId("source"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 10f,
            height = 10f,
            latex = "x^2",
            svg = "<svg/>",
            svgWidth = 10f,
            svgHeight = 10f,
            createdAt = now
        )
        val result = source.copy(
            id = dev.mnote.core.model.ItemId("result"),
            z = 1,
            sourceMathId = source.id,
            sourceRevision = "x^2",
            kernelOperation = "SIMPLIFY"
        )
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(source, result)
        )
        assertFalse(result.isStaleKernelResult(page))
        assertFalse(source.isStaleKernelResult(page))
        assertTrue(
            result.isStaleKernelResult(page.copy(mathBlocks = listOf(result)))
        )
        assertTrue(
            result.isStaleKernelResult(
                page.copy(mathBlocks = listOf(source.copy(latex = "x^3"), result))
            )
        )
        assertEquals("x", detectKernelVariable("\\frac{x^2-1}{x-1}"))
        assertEquals("y", detectKernelVariable("\\sin(y)"))
        assertEquals("x", detectKernelVariable("\\frac{\\pi}{2}"))
        assertEquals(KernelOperation.SOLVE, kernelOperationFromName("SOLVE"))
        assertNull(kernelOperationFromName("NOPE"))
        assertNull(kernelOperationFromName(null))
    }

    private suspend fun createViewModel(kernel: MathKernel): Pair<EditorViewModel, FakeNotebookRepository> {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Kernel",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val settings = FakeSettingsRepository(
            initialKernel = KernelSettings(enabled = true, consentGranted = true)
        )
        val service = KernelService(
            kernelFactory = { kernel },
            dispatcher = Dispatchers.Unconfined
        )
        val viewModel = EditorViewModel(
            created.notebook.id,
            repository,
            settingsRepository = settings,
            kernelService = service
        )
        viewModel.insertMathBlock(draft("x^2"))
        return viewModel to repository
    }

    private fun draft(latex: String, width: Float = 100f, height: Float = 40f): MathBlockDraft = MathBlockDraft(
        latex = latex,
        svg = "<svg width=\"${width.toInt()}\" height=\"${height.toInt()}\"></svg>",
        svgWidth = width,
        svgHeight = height
    )

    private class FixedLatexKernel(var latex: String) : MathKernel {
        override val id: String = "fake"

        override suspend fun capabilities(): KernelCapabilities = MockMathKernel.DEFAULT_CAPABILITIES

        override suspend fun execute(request: KernelRequest): KernelResult =
            KernelResult.Success(requestId = request.id, latex = latex)
    }
}
