package dev.mnote.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SettingsUiState(val pageSetup: PageSetup = PageSetup(), val isLoading: Boolean = true)

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.pageSetup.collect { setup ->
                _state.value = SettingsUiState(pageSetup = setup, isLoading = false)
            }
        }
    }

    fun setPageFormat(format: PageFormat) {
        viewModelScope.launch {
            repository.setPageFormat(format)
        }
    }

    fun setOrientation(orientation: PageOrientation) {
        viewModelScope.launch {
            repository.setOrientation(orientation)
        }
    }

    companion object {
        fun factory(repository: SettingsRepository) = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
