package dev.mnote.app.ui.settings

import dev.mnote.app.settings.FakeSettingsRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import kotlin.test.assertEquals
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
    }

    @Test
    fun `changes are written through the repository`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.setOrientation(PageOrientation.LANDSCAPE)
        viewModel.setPageFormat(PageFormat.SLIDE_16_9)

        assertEquals(
            PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE),
            repository.pageSetup.value
        )
        assertEquals(
            PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE),
            viewModel.state.value.pageSetup
        )
    }
}
