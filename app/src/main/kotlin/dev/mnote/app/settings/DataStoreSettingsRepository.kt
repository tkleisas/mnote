package dev.mnote.app.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {
    override val pageSetup: Flow<PageSetup> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences -> preferences.toPageSetup() }

    override suspend fun currentPageSetup(): PageSetup = pageSetup.first()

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

    private fun Preferences.toPageSetup(): PageSetup = PageSetup(
        format = this[FORMAT_KEY]
            ?.let { stored -> PageFormat.entries.firstOrNull { it.name == stored } }
            ?: PageFormat.A4,
        orientation = this[ORIENTATION_KEY]
            ?.let { stored -> PageOrientation.entries.firstOrNull { it.name == stored } }
            ?: PageOrientation.PORTRAIT
    )

    private companion object {
        val FORMAT_KEY = stringPreferencesKey("page_format")
        val ORIENTATION_KEY = stringPreferencesKey("page_orientation")
    }
}
