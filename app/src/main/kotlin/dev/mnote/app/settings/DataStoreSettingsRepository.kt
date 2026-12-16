package dev.mnote.app.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Suppress("TooManyFunctions")
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {
    private val safeData = dataStore.data.catch { error ->
        if (error is IOException) {
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    override val pageSetup: Flow<PageSetup> = safeData
        .map { preferences -> preferences.toPageSetup() }

    override val pageTemplate: Flow<PageTemplate> = safeData
        .map { preferences -> preferences.toPageTemplate() }

    override val chromePreferences: Flow<ChromePreferences> = safeData
        .map { preferences -> preferences.toChromePreferences() }

    override val mathEditorMode: Flow<MathEditorMode> = safeData
        .map { preferences -> preferences.toMathEditorMode() }

    override val kernelSettings: Flow<KernelSettings> = safeData
        .map { preferences -> preferences.toKernelSettings() }

    override suspend fun currentPageSetup(): PageSetup = pageSetup.first()

    override suspend fun currentPageTemplate(): PageTemplate = pageTemplate.first()

    override suspend fun currentChromePreferences(): ChromePreferences = chromePreferences.first()

    override suspend fun currentMathEditorMode(): MathEditorMode = mathEditorMode.first()

    override suspend fun currentKernelSettings(): KernelSettings = kernelSettings.first()

    override suspend fun setPageFormat(format: PageFormat) {
        dataStore.edit { preferences ->
            preferences[FORMAT_KEY] = format.name
        }
    }

    override suspend fun setOrientation(orientation: PageOrientation) {
        dataStore.edit { preferences ->
            preferences[ORIENTATION_KEY] = orientation.name
        }
    }

    override suspend fun setPageTemplate(template: PageTemplate) {
        dataStore.edit { preferences ->
            preferences[TEMPLATE_KEY] = template.name
        }
    }

    override suspend fun setMathEditorMode(mode: MathEditorMode) {
        dataStore.edit { preferences ->
            preferences[MATH_EDITOR_MODE_KEY] = mode.name
        }
    }

    override suspend fun setKernelEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[KERNEL_ENABLED_KEY] = enabled
        }
    }

    override suspend fun setKernelConsent(granted: Boolean) {
        dataStore.edit { preferences ->
            preferences[KERNEL_CONSENT_KEY] = granted
            if (!granted) {
                preferences[KERNEL_ENABLED_KEY] = false
            }
        }
    }

    override suspend fun setPaletteMode(mode: PaletteMode) {
        dataStore.edit { preferences ->
            preferences[PALETTE_MODE_KEY] = mode.name
        }
    }

    override suspend fun setPaletteSide(side: PaletteSide) {
        dataStore.edit { preferences ->
            preferences[PALETTE_SIDE_KEY] = side.name
        }
    }

    override suspend fun setNotebookChipMode(mode: NotebookChipMode) {
        dataStore.edit { preferences ->
            preferences[CHIP_MODE_KEY] = mode.name
        }
    }

    override suspend fun setHideSystemBars(hide: Boolean) {
        dataStore.edit { preferences ->
            preferences[HIDE_BARS_KEY] = hide
        }
    }

    override suspend fun setFreePalettePosition(x: Float, y: Float) {
        dataStore.edit { preferences ->
            preferences[PALETTE_X_KEY] = x.coerceIn(0f, 1f)
            preferences[PALETTE_Y_KEY] = y.coerceIn(0f, 1f)
        }
    }

    override suspend fun setEdgePaletteY(y: Float) {
        dataStore.edit { preferences ->
            preferences[EDGE_Y_KEY] = y.coerceIn(0f, 1f)
        }
    }

    override suspend fun resetPalettePosition() {
        dataStore.edit { preferences ->
            preferences[PALETTE_X_KEY] = ChromePreferences.DEFAULT_PALETTE_X
            preferences[PALETTE_Y_KEY] = ChromePreferences.DEFAULT_PALETTE_Y
            preferences[EDGE_Y_KEY] = ChromePreferences.DEFAULT_EDGE_Y
        }
    }

    private fun Preferences.toPageSetup(): PageSetup = PageSetup(
        format = this[FORMAT_KEY]
            ?.let { stored -> PageFormat.entries.firstOrNull { it.name == stored } }
            ?: PageFormat.A4,
        orientation = this[ORIENTATION_KEY]
            ?.let { stored -> PageOrientation.entries.firstOrNull { it.name == stored } }
            ?: PageOrientation.PORTRAIT
    )

    private fun Preferences.toPageTemplate(): PageTemplate = this[TEMPLATE_KEY]
        ?.let { stored -> PageTemplate.entries.firstOrNull { it.name == stored } }
        ?: PageTemplate.DOTTED

    private fun Preferences.toMathEditorMode(): MathEditorMode = this[MATH_EDITOR_MODE_KEY]
        ?.let { stored -> MathEditorMode.entries.firstOrNull { it.name == stored } }
        ?: MathEditorMode.VISUAL

    private fun Preferences.toKernelSettings(): KernelSettings {
        val consent = this[KERNEL_CONSENT_KEY] ?: false
        return KernelSettings(
            enabled = (this[KERNEL_ENABLED_KEY] ?: false) && consent,
            consentGranted = consent
        )
    }

    private fun Preferences.toChromePreferences(): ChromePreferences = ChromePreferences(
        paletteMode = this[PALETTE_MODE_KEY]
            ?.let { stored -> PaletteMode.entries.firstOrNull { it.name == stored } }
            ?: PaletteMode.EDGE_SNAP,
        paletteSide = this[PALETTE_SIDE_KEY]
            ?.let { stored -> PaletteSide.entries.firstOrNull { it.name == stored } }
            ?: PaletteSide.RIGHT,
        notebookChipMode = this[CHIP_MODE_KEY]
            ?.let { stored -> NotebookChipMode.entries.firstOrNull { it.name == stored } }
            ?: NotebookChipMode.COMPACT,
        hideSystemBars = this[HIDE_BARS_KEY] ?: true,
        paletteX = this[PALETTE_X_KEY] ?: ChromePreferences.DEFAULT_PALETTE_X,
        paletteY = this[PALETTE_Y_KEY] ?: ChromePreferences.DEFAULT_PALETTE_Y,
        edgeY = this[EDGE_Y_KEY] ?: ChromePreferences.DEFAULT_EDGE_Y
    )

    private companion object {
        val FORMAT_KEY = stringPreferencesKey("page_format")
        val ORIENTATION_KEY = stringPreferencesKey("page_orientation")
        val TEMPLATE_KEY = stringPreferencesKey("page_template")
        val MATH_EDITOR_MODE_KEY = stringPreferencesKey("math_editor_mode")
        val KERNEL_ENABLED_KEY = booleanPreferencesKey("kernel_enabled")
        val KERNEL_CONSENT_KEY = booleanPreferencesKey("kernel_consent")
        val PALETTE_MODE_KEY = stringPreferencesKey("chrome_palette_mode")
        val PALETTE_SIDE_KEY = stringPreferencesKey("chrome_palette_side")
        val CHIP_MODE_KEY = stringPreferencesKey("chrome_chip_mode")
        val HIDE_BARS_KEY = booleanPreferencesKey("chrome_hide_system_bars")
        val PALETTE_X_KEY = floatPreferencesKey("chrome_palette_x")
        val PALETTE_Y_KEY = floatPreferencesKey("chrome_palette_y")
        val EDGE_Y_KEY = floatPreferencesKey("chrome_edge_y")
    }
}
