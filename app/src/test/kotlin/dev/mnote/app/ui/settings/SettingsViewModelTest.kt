package dev.mnote.app.ui.settings

import android.graphics.Bitmap
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.MockMathKernel
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `settings are exposed from the repository`() {
        val setup = PageSetup(
            format = PageFormat.SLIDE_16_10,
            orientation = PageOrientation.LANDSCAPE
        )
        val viewModel = SettingsViewModel(FakeSettingsRepository(setup))

        assertEquals(false, viewModel.state.value.isLoading)
        assertEquals(setup, viewModel.state.value.pageSetup)
        assertEquals(PageTemplate.DOTTED, viewModel.state.value.pageTemplate)
        assertEquals(ChromePreferences(), viewModel.state.value.chrome)
        assertEquals(MathEditorMode.VISUAL, viewModel.state.value.mathEditorMode)
    }

    @Test
    fun `changes are written through the repository`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.setOrientation(PageOrientation.LANDSCAPE)
        viewModel.setPageFormat(PageFormat.SLIDE_16_9)
        viewModel.setPageTemplate(PageTemplate.GRID)

        assertEquals(
            PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE),
            repository.pageSetup.value
        )
        assertEquals(PageTemplate.GRID, repository.pageTemplate.value)
        assertEquals(PageTemplate.GRID, viewModel.state.value.pageTemplate)
        assertEquals(
            PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE),
            viewModel.state.value.pageSetup
        )
    }

    @Test
    fun `chrome choices are written through the repository`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.setPaletteMode(PaletteMode.DOCKED)
        viewModel.setPaletteSide(PaletteSide.LEFT)
        viewModel.setNotebookChipMode(NotebookChipMode.EXPANDED)
        viewModel.setHideSystemBars(false)

        assertEquals(
            ChromePreferences(
                paletteMode = PaletteMode.DOCKED,
                paletteSide = PaletteSide.LEFT,
                notebookChipMode = NotebookChipMode.EXPANDED,
                hideSystemBars = false
            ),
            repository.chromePreferences.value
        )
        assertEquals(
            repository.chromePreferences.value,
            viewModel.state.value.chrome
        )
    }

    @Test
    fun `recognition model state is exposed and deletion updates it`() {
        val service = FakeRecognitionService(installed = true)
        val viewModel = SettingsViewModel(FakeSettingsRepository(), service)

        assertTrue(viewModel.state.value.recognitionModelInstalled)

        viewModel.deleteRecognitionModel()

        assertEquals(1, service.deleteCalls)
        assertFalse(viewModel.state.value.recognitionModelInstalled)
        assertFalse(viewModel.state.value.recognitionModelBusy)
        assertFalse(viewModel.state.value.recognitionModelError)
    }

    @Test
    fun `recognition deletion failure is surfaced`() {
        val service = FakeRecognitionService(installed = true, failDelete = true)
        val viewModel = SettingsViewModel(FakeSettingsRepository(), service)

        viewModel.deleteRecognitionModel()

        assertTrue(viewModel.state.value.recognitionModelInstalled)
        assertTrue(viewModel.state.value.recognitionModelError)
        assertFalse(viewModel.state.value.recognitionModelBusy)
    }

    @Test
    fun `kernel is opt-in with explicit consent and disabling clears it`() {
        val repository = FakeSettingsRepository()
        val viewModel =
            SettingsViewModel(
                repository,
                kernelService = KernelService(kernelFactory = {
                    MockMathKernel()
                }, dispatcher = Dispatchers.Unconfined)
            )

        assertFalse(viewModel.state.value.kernel.active)
        viewModel.enableKernelWithConsent()
        assertEquals(
            KernelSettings(enabled = true, consentGranted = true),
            repository.kernelSettings.value
        )
        assertTrue(viewModel.state.value.kernel.active)

        viewModel.disableKernel()
        assertEquals(KernelSettings(), repository.kernelSettings.value)
        assertFalse(viewModel.state.value.kernel.active)
    }

    @Test
    fun `kernel diagnostic stays unavailable and does not construct kernel when disabled`() {
        var factoryCalls = 0
        val service = KernelService(
            kernelFactory = {
                factoryCalls++
                MockMathKernel(id = "fake")
            },
            dispatcher = Dispatchers.Unconfined
        )
        val viewModel = SettingsViewModel(FakeSettingsRepository(), kernelService = service)

        viewModel.runKernelDiagnostic()

        val report = viewModel.state.value.kernelDiagnostic
        assertTrue(report != null)
        assertFalse(report!!.available)
        assertEquals(KernelErrorKind.UNAVAILABLE, report.errorKind)
        assertFalse(viewModel.state.value.kernelDiagnosticRunning)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `kernel diagnostic exposes ready adapter and capabilities when enabled`() {
        val repository = FakeSettingsRepository(
            initialKernel = KernelSettings(enabled = true, consentGranted = true)
        )
        val service = KernelService({ MockMathKernel(id = "fake") }, Dispatchers.Unconfined)
        val viewModel = SettingsViewModel(repository, kernelService = service)

        viewModel.runKernelDiagnostic()

        val report = viewModel.state.value.kernelDiagnostic
        assertTrue(report != null)
        assertTrue(report!!.available)
        assertEquals("fake", report.adapterId)
        assertTrue(report.operations.isNotEmpty())
        assertTrue(report.offlineOnly)
        assertFalse(viewModel.state.value.kernelDiagnosticRunning)
    }

    @Test
    fun `kernel is inactive when enabled without consent`() {
        val repository = FakeSettingsRepository(
            initialKernel = KernelSettings(enabled = true, consentGranted = false)
        )
        var factoryCalls = 0
        val viewModel = SettingsViewModel(
            repository,
            kernelService = KernelService(
                kernelFactory = {
                    factoryCalls++
                    MockMathKernel()
                },
                dispatcher = Dispatchers.Unconfined
            )
        )

        viewModel.runKernelDiagnostic()

        assertEquals(KernelErrorKind.UNAVAILABLE, viewModel.state.value.kernelDiagnostic?.errorKind)
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `math editor mode is written through the repository`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.setMathEditorMode(MathEditorMode.LATEX)

        assertEquals(MathEditorMode.LATEX, repository.mathEditorMode.value)
        assertEquals(MathEditorMode.LATEX, viewModel.state.value.mathEditorMode)
    }
}

private class FakeRecognitionService(private var installed: Boolean, private val failDelete: Boolean = false) :
    MathRecognitionService {
    var deleteCalls: Int = 0
        private set

    override fun isModelInstalled(): Boolean = installed

    override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

    override suspend fun deleteModel() {
        deleteCalls++
        if (failDelete) error("delete failed")
        installed = false
    }

    override suspend fun recognize(bitmap: Bitmap): String = ""
}
