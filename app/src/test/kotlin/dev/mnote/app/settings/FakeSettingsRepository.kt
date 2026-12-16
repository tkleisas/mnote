package dev.mnote.app.settings

import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(
    initial: PageSetup = PageSetup(),
    initialTemplate: PageTemplate = PageTemplate.DOTTED,
    initialChrome: ChromePreferences = ChromePreferences(),
    initialMathEditorMode: MathEditorMode = MathEditorMode.VISUAL,
    initialKernel: KernelSettings = KernelSettings()
) : SettingsRepository {
    private val _pageSetup = MutableStateFlow(initial)
    override val pageSetup: StateFlow<PageSetup> = _pageSetup.asStateFlow()

    private val _pageTemplate = MutableStateFlow(initialTemplate)
    override val pageTemplate: StateFlow<PageTemplate> = _pageTemplate.asStateFlow()

    private val _chromePreferences = MutableStateFlow(initialChrome)
    override val chromePreferences: StateFlow<ChromePreferences> = _chromePreferences.asStateFlow()

    private val _mathEditorMode = MutableStateFlow(initialMathEditorMode)
    override val mathEditorMode: StateFlow<MathEditorMode> = _mathEditorMode.asStateFlow()

    private val _kernelSettings = MutableStateFlow(initialKernel)
    override val kernelSettings: StateFlow<KernelSettings> = _kernelSettings.asStateFlow()

    override suspend fun currentPageSetup(): PageSetup = _pageSetup.value

    override suspend fun currentPageTemplate(): PageTemplate = _pageTemplate.value

    override suspend fun currentChromePreferences(): ChromePreferences = _chromePreferences.value

    override suspend fun currentMathEditorMode(): MathEditorMode = _mathEditorMode.value

    override suspend fun currentKernelSettings(): KernelSettings = _kernelSettings.value

    override suspend fun setPageFormat(format: PageFormat) {
        _pageSetup.update { it.copy(format = format) }
    }

    override suspend fun setOrientation(orientation: PageOrientation) {
        _pageSetup.update { it.copy(orientation = orientation) }
    }

    override suspend fun setPageTemplate(template: PageTemplate) {
        _pageTemplate.value = template
    }

    override suspend fun setMathEditorMode(mode: MathEditorMode) {
        _mathEditorMode.value = mode
    }

    override suspend fun setKernelEnabled(enabled: Boolean) {
        _kernelSettings.update { current ->
            KernelSettings(
                enabled = enabled && current.consentGranted,
                consentGranted = current.consentGranted
            )
        }
    }

    override suspend fun setKernelConsent(granted: Boolean) {
        _kernelSettings.update { current ->
            KernelSettings(
                enabled = if (granted) current.enabled else false,
                consentGranted = granted
            )
        }
    }

    override suspend fun setPaletteMode(mode: PaletteMode) {
        _chromePreferences.update { it.copy(paletteMode = mode) }
    }

    override suspend fun setPaletteSide(side: PaletteSide) {
        _chromePreferences.update { it.copy(paletteSide = side) }
    }

    override suspend fun setNotebookChipMode(mode: NotebookChipMode) {
        _chromePreferences.update { it.copy(notebookChipMode = mode) }
    }

    override suspend fun setHideSystemBars(hide: Boolean) {
        _chromePreferences.update { it.copy(hideSystemBars = hide) }
    }

    override suspend fun setFreePalettePosition(x: Float, y: Float) {
        _chromePreferences.update { it.copy(paletteX = x, paletteY = y) }
    }

    override suspend fun setEdgePaletteY(y: Float) {
        _chromePreferences.update { it.copy(edgeY = y) }
    }

    override suspend fun resetPalettePosition() {
        _chromePreferences.update {
            it.copy(
                paletteX = ChromePreferences.DEFAULT_PALETTE_X,
                paletteY = ChromePreferences.DEFAULT_PALETTE_Y,
                edgeY = ChromePreferences.DEFAULT_EDGE_Y
            )
        }
    }
}
