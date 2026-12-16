@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dev.mnote.app.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import java.io.File
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `settings are persisted and read back`() = runTest {
        val file = File(tempFolder.root, "settings.preferences_pb")
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )

        try {
            val repository = DataStoreSettingsRepository(dataStore)

            assertEquals(PageSetup(), repository.currentPageSetup())
            assertEquals(PageTemplate.DOTTED, repository.currentPageTemplate())
            assertEquals(MathEditorMode.VISUAL, repository.currentMathEditorMode())

            repository.setPageFormat(PageFormat.SLIDE_16_9)
            repository.setOrientation(PageOrientation.LANDSCAPE)
            repository.setPageTemplate(PageTemplate.GRID)
            repository.setMathEditorMode(MathEditorMode.LATEX)

            assertEquals(
                PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE),
                repository.currentPageSetup()
            )
            assertEquals(PageTemplate.GRID, repository.currentPageTemplate())
            assertEquals(MathEditorMode.LATEX, repository.currentMathEditorMode())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `kernel settings default off require consent and reset when consent is revoked`() = runTest {
        val file = File(tempFolder.root, "kernel.preferences_pb")
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        try {
            val repository = DataStoreSettingsRepository(dataStore)

            assertEquals(KernelSettings(), repository.currentKernelSettings())

            repository.setKernelEnabled(true)
            assertEquals(
                KernelSettings(enabled = false, consentGranted = false),
                repository.currentKernelSettings()
            )

            repository.setKernelConsent(true)
            assertEquals(
                KernelSettings(enabled = true, consentGranted = true),
                repository.currentKernelSettings()
            )

            repository.setKernelConsent(false)
            assertEquals(KernelSettings(), repository.currentKernelSettings())

            repository.setKernelConsent(true)
            repository.setKernelEnabled(true)
            assertEquals(
                KernelSettings(enabled = true, consentGranted = true),
                repository.currentKernelSettings()
            )
            repository.setKernelEnabled(false)
            assertEquals(
                KernelSettings(enabled = false, consentGranted = true),
                repository.currentKernelSettings()
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `chrome preferences are persisted and reset`() = runTest {
        val file = File(tempFolder.root, "chrome.preferences_pb")
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )

        try {
            val repository = DataStoreSettingsRepository(dataStore)

            assertEquals(ChromePreferences(), repository.currentChromePreferences())

            repository.setPaletteMode(PaletteMode.DOCKED)
            repository.setPaletteSide(PaletteSide.LEFT)
            repository.setNotebookChipMode(NotebookChipMode.EXPANDED)
            repository.setHideSystemBars(false)
            repository.setFreePalettePosition(0.2f, 0.3f)
            repository.setEdgePaletteY(0.4f)

            assertEquals(
                ChromePreferences(
                    paletteMode = PaletteMode.DOCKED,
                    paletteSide = PaletteSide.LEFT,
                    notebookChipMode = NotebookChipMode.EXPANDED,
                    hideSystemBars = false,
                    paletteX = 0.2f,
                    paletteY = 0.3f,
                    edgeY = 0.4f
                ),
                repository.currentChromePreferences()
            )

            repository.resetPalettePosition()

            assertEquals(
                ChromePreferences.DEFAULT_PALETTE_X,
                repository.currentChromePreferences().paletteX
            )
            assertEquals(
                ChromePreferences.DEFAULT_PALETTE_Y,
                repository.currentChromePreferences().paletteY
            )
            assertEquals(
                ChromePreferences.DEFAULT_EDGE_Y,
                repository.currentChromePreferences().edgeY
            )
        } finally {
            scope.cancel()
        }
    }
}
