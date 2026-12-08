package dev.mnote.app.settings

import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val pageSetup: Flow<PageSetup>

    suspend fun currentPageSetup(): PageSetup

    suspend fun setPageFormat(format: PageFormat)

    suspend fun setOrientation(orientation: PageOrientation)
}
