package dev.mnote.app.settings

import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val pageSetup: Flow<PageSetup>
    val chromePreferences: Flow<ChromePreferences>

    suspend fun currentPageSetup(): PageSetup

    suspend fun currentChromePreferences(): ChromePreferences

    suspend fun setPageFormat(format: PageFormat)

    suspend fun setOrientation(orientation: PageOrientation)

    suspend fun setPaletteMode(mode: PaletteMode)

    suspend fun setPaletteSide(side: PaletteSide)

    suspend fun setNotebookChipMode(mode: NotebookChipMode)

    suspend fun setHideSystemBars(hide: Boolean)

    suspend fun setFreePalettePosition(x: Float, y: Float)

    suspend fun setEdgePaletteY(y: Float)

    suspend fun resetPalettePosition()
}
