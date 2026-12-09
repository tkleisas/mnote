package dev.mnote.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class SettingsUiState(
    val pageSetup: PageSetup = PageSetup(),
    val pageTemplate: PageTemplate = PageTemplate.DOTTED,
    val chrome: ChromePreferences = ChromePreferences(),
    val mathEditorMode: MathEditorMode = MathEditorMode.VISUAL,
    val isLoading: Boolean = true
)

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.pageSetup,
                repository.pageTemplate,
                repository.chromePreferences,
                repository.mathEditorMode
            ) { setup, template, chrome, mathEditorMode ->
                SettingsUiState(
                    pageSetup = setup,
                    pageTemplate = template,
                    chrome = chrome,
                    mathEditorMode = mathEditorMode,
                    isLoading = false
                )
            }.collect { _state.value = it }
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

    fun setPageTemplate(template: PageTemplate) {
        viewModelScope.launch {
            repository.setPageTemplate(template)
        }
    }

    fun setMathEditorMode(mode: MathEditorMode) {
        viewModelScope.launch {
            repository.setMathEditorMode(mode)
        }
    }

    fun setPaletteMode(mode: PaletteMode) {
        viewModelScope.launch {
            repository.setPaletteMode(mode)
        }
    }

    fun setPaletteSide(side: PaletteSide) {
        viewModelScope.launch {
            repository.setPaletteSide(side)
        }
    }

    fun setNotebookChipMode(mode: NotebookChipMode) {
        viewModelScope.launch {
            repository.setNotebookChipMode(mode)
        }
    }

    fun setHideSystemBars(hide: Boolean) {
        viewModelScope.launch {
            repository.setHideSystemBars(hide)
        }
    }

    fun resetPalettePosition() {
        viewModelScope.launch {
            repository.resetPalettePosition()
        }
    }

    companion object {
        fun factory(repository: SettingsRepository) = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
