package dev.mnote.app.ui.editor

import dev.mnote.app.kernel.KernelPlotRange
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.plot.isStale
import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.kernel.KernelCapabilities
import dev.mnote.core.kernel.KernelCurve2D
import dev.mnote.core.kernel.KernelError
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelPlot
import dev.mnote.core.kernel.KernelPlot2D
import dev.mnote.core.kernel.KernelPlot3D
import dev.mnote.core.kernel.KernelPoint2D
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.KernelSurface3D
import dev.mnote.core.kernel.MathKernel
import dev.mnote.core.kernel.MockMathKernel
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotSpec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class EditorKernelPlotTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun kernelCurveCreatesLinkedUndoablePlot() = runTest {
        val kernel = FakePlotKernel { request ->
            KernelResult.Success(
                requestId = request.id,
                latex = request.latex,
                plot = sampleCurve()
            )
        }
        val (viewModel, repository) = createViewModel(kernel)
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())

        viewModel.requestKernelPlot(
            source,
            KernelOperation.PLOT_2D,
            KernelPlotRange(-2.0, 2.0, samples = 20)
        )

        val request = assertNotNull(kernel.lastRequest)
        assertEquals(KernelOperation.PLOT_2D, request.operation)
        assertEquals("x^2", request.latex)
        assertEquals("-2.0", request.parameters["xMin"])
        assertEquals("2.0", request.parameters["xMax"])
        assertEquals("20", request.parameters["samples"])
        assertNull(request.parameters["yMin"])

        val page = requireNotNull(viewModel.state.value.page)
        val plot = page.plots.single()
        assertEquals(source.id, plot.sourceMathId)
        assertEquals("x^2", plot.sourceRevision)
        val spec = plot.spec as PlotSpec.Curve2D
        assertEquals("x^2", spec.expressionLatex)
        assertEquals(1.0, spec.series.single().points.last().y, 0.0001)
        assertFalse(plot.isStale(page))
        assertFalse(viewModel.state.value.kernelOperationRunning)
        assertEquals(1, repository.getPage(page.id)?.plots?.size)

        viewModel.undo()
        assertTrue(viewModel.state.value.page?.plots.isNullOrEmpty())
        viewModel.redo()
        assertEquals(source.id, viewModel.state.value.page?.plots?.single()?.sourceMathId)
    }

    @Test
    fun kernelSurfaceCreatesLinked3dPlotWithYParameters() = runTest {
        val kernel = FakePlotKernel { request ->
            KernelResult.Success(
                requestId = request.id,
                plot = KernelPlot3D(
                    surfaces = listOf(
                        KernelSurface3D(
                            xValues = listOf(-1.0, 1.0),
                            yValues = listOf(-2.0, 2.0),
                            zValues = listOf(listOf(5.0, 5.0), listOf(5.0, 5.0))
                        )
                    )
                )
            )
        }
        val (viewModel, _) = createViewModel(kernel)
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())

        viewModel.requestKernelPlot(
            source,
            KernelOperation.PLOT_3D,
            KernelPlotRange(-1.0, 1.0, -2.0, 2.0, samples = 12)
        )

        val request = assertNotNull(kernel.lastRequest)
        assertEquals(KernelOperation.PLOT_3D, request.operation)
        assertEquals("-2.0", request.parameters["yMin"])
        assertEquals("2.0", request.parameters["yMax"])
        assertEquals("12", request.parameters["samples"])
        val plot = requireNotNull(viewModel.state.value.page?.plots?.single())
        val spec = plot.spec as PlotSpec.Surface3D
        assertEquals(source.id, plot.sourceMathId)
        assertEquals(5.0, spec.zValues.first().first())
        assertEquals(2.0, spec.yValues.last())
    }

    @Suppress("LongMethod")
    @Test
    fun disabledKernelOrMissingPlotFailsWithoutInsertion() = runTest {
        var factoryCalls = 0
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Kernel plot disabled",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val settings = FakeSettingsRepository(initialKernel = KernelSettings())
        val service = KernelService(
            kernelFactory = {
                factoryCalls++
                MockMathKernel()
            },
            dispatcher = Dispatchers.Unconfined
        )
        val disabledViewModel = EditorViewModel(
            created.notebook.id,
            repository,
            settingsRepository = settings,
            kernelService = service
        )
        disabledViewModel.insertMathBlock(draft("x^2"))
        val source = requireNotNull(disabledViewModel.state.value.page?.mathBlocks?.single())

        disabledViewModel.requestKernelPlot(
            source,
            KernelOperation.PLOT_2D,
            KernelPlotRange(-1.0, 1.0)
        )
        assertEquals(EditorError.KERNEL_UNAVAILABLE, disabledViewModel.state.value.error)
        assertTrue(disabledViewModel.state.value.page?.plots.isNullOrEmpty())
        assertEquals(0, factoryCalls)

        val noPlotKernel = FakePlotKernel { request ->
            KernelResult.Success(requestId = request.id, latex = "x^2")
        }
        val (activeViewModel, _) = createViewModel(noPlotKernel)
        val activeSource = requireNotNull(activeViewModel.state.value.page?.mathBlocks?.single())
        activeViewModel.requestKernelPlot(
            activeSource,
            KernelOperation.PLOT_2D,
            KernelPlotRange(-1.0, 1.0)
        )
        assertEquals(EditorError.KERNEL_FAILED, activeViewModel.state.value.error)
        assertTrue(activeViewModel.state.value.page?.plots.isNullOrEmpty())

        val failureKernel = FakePlotKernel { request ->
            KernelResult.Failure(
                request.id,
                KernelError(KernelErrorKind.INVALID_INPUT, "bad range")
            )
        }
        val (failureViewModel, _) = createViewModel(failureKernel)
        val failureSource = requireNotNull(failureViewModel.state.value.page?.mathBlocks?.single())
        failureViewModel.requestKernelPlot(
            failureSource,
            KernelOperation.PLOT_3D,
            KernelPlotRange(-1.0, 1.0, -1.0, 1.0)
        )
        assertEquals(EditorError.KERNEL_FAILED, failureViewModel.state.value.error)
        assertTrue(failureViewModel.state.value.page?.plots.isNullOrEmpty())
    }

    @Test
    fun linkedKernelPlotBecomesStaleWhenSourceFormulaChanges() = runTest {
        val kernel = FakePlotKernel { request ->
            KernelResult.Success(request.id, plot = sampleCurve())
        }
        val (viewModel, _) = createViewModel(kernel)
        val source = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        viewModel.requestKernelPlot(
            source,
            KernelOperation.PLOT_2D,
            KernelPlotRange(-1.0, 1.0)
        )
        assertFalse(
            requireNotNull(viewModel.state.value.page?.plots?.single()).isStale(
                requireNotNull(viewModel.state.value.page)
            )
        )

        viewModel.updateMathBlock(source, draft("x^3"))
        val changedPage = requireNotNull(viewModel.state.value.page)
        val plot = changedPage.plots.single()
        assertTrue(plot.isStale(changedPage))
        assertEquals("x^2", plot.sourceRevision)
        assertEquals("x^3", changedPage.mathBlocks.first { it.id == source.id }.latex)
    }

    private suspend fun createViewModel(kernel: MathKernel): Pair<EditorViewModel, FakeNotebookRepository> {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Kernel plot",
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

    private fun draft(latex: String): MathBlockDraft = MathBlockDraft(
        latex = latex,
        svg = "<svg width=\"100\" height=\"40\"></svg>",
        svgWidth = 100f,
        svgHeight = 40f
    )

    private fun sampleCurve(): KernelPlot2D = KernelPlot2D(
        series = listOf(
            KernelCurve2D(
                "y = x^2",
                listOf(KernelPoint2D(-1.0, 1.0), KernelPoint2D(1.0, 1.0))
            )
        ),
        xMin = -1.0,
        xMax = 1.0
    )

    private class FakePlotKernel(private val response: (KernelRequest) -> KernelResult) : MathKernel {
        override val id: String = "fake-plot"
        var lastRequest: KernelRequest? = null
            private set

        override suspend fun capabilities(): KernelCapabilities = MockMathKernel.DEFAULT_CAPABILITIES

        override suspend fun execute(request: KernelRequest): KernelResult {
            lastRequest = request
            return response(request)
        }
    }
}
