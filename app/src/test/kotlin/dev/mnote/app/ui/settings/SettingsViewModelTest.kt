package dev.mnote.app.ui.settings

import android.graphics.Bitmap
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
