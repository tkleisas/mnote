package dev.mnote.app.settings

import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: PageSetup = PageSetup()) : SettingsRepository {
    private val _pageSetup = MutableStateFlow(initial)
    override val pageSetup: StateFlow<PageSetup> = _pageSetup.asStateFlow()

    override suspend fun currentPageSetup(): PageSetup = _pageSetup.value

    override suspend fun setPageFormat(format: PageFormat) {
        _pageSetup.update { it.copy(format = format) }
    }

    override suspend fun setOrientation(orientation: PageOrientation) {
        _pageSetup.update { it.copy(orientation = orientation) }
    }
}
