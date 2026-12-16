package dev.mnote.app.settings

import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions")
interface SettingsRepository {
    val pageSetup: Flow<PageSetup>
    val pageTemplate: Flow<PageTemplate>
    val chromePreferences: Flow<ChromePreferences>
    val mathEditorMode: Flow<MathEditorMode>
    val kernelSettings: Flow<KernelSettings>

    suspend fun currentPageSetup(): PageSetup

    suspend fun currentPageTemplate(): PageTemplate

    suspend fun currentChromePreferences(): ChromePreferences

    suspend fun currentMathEditorMode(): MathEditorMode

    suspend fun currentKernelSettings(): KernelSettings

    suspend fun setPageFormat(format: PageFormat)

    suspend fun setOrientation(orientation: PageOrientation)

    suspend fun setPageTemplate(template: PageTemplate)

    suspend fun setMathEditorMode(mode: MathEditorMode)

    suspend fun setKernelEnabled(enabled: Boolean)

    suspend fun setKernelConsent(granted: Boolean)

    suspend fun setPaletteMode(mode: PaletteMode)

    suspend fun setPaletteSide(side: PaletteSide)

    suspend fun setNotebookChipMode(mode: NotebookChipMode)

    suspend fun setHideSystemBars(hide: Boolean)

    suspend fun setFreePalettePosition(x: Float, y: Float)

    suspend fun setEdgePaletteY(y: Float)

    suspend fun resetPalettePosition()
}
