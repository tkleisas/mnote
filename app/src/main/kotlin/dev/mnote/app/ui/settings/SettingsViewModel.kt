package dev.mnote.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.kernel.KernelDiagnosticReport
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageSetup
import dev.mnote.core.model.PageTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val pageSetup: PageSetup = PageSetup(),
    val pageTemplate: PageTemplate = PageTemplate.DOTTED,
    val chrome: ChromePreferences = ChromePreferences(),
    val mathEditorMode: MathEditorMode = MathEditorMode.VISUAL,
    val kernel: KernelSettings = KernelSettings(),
    val kernelDiagnostic: KernelDiagnosticReport? = null,
    val kernelDiagnosticRunning: Boolean = false,
    val isLoading: Boolean = true,
    val recognitionModelInstalled: Boolean = false,
    val recognitionModelBusy: Boolean = false,
    val recognitionModelError: Boolean = false
)

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val recognitionService: MathRecognitionService? = null,
    private val kernelService: KernelService? = null
) : ViewModel() {
    private val _state = MutableStateFlow(
        SettingsUiState(
            recognitionModelInstalled = recognitionService?.isModelInstalled() == true
        )
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.pageSetup,
                repository.pageTemplate,
                repository.chromePreferences,
                repository.mathEditorMode,
                repository.kernelSettings
            ) { setup, template, chrome, mathEditorMode, kernel ->
                SettingsUiState(
                    pageSetup = setup,
                    pageTemplate = template,
                    chrome = chrome,
                    mathEditorMode = mathEditorMode,
                    kernel = kernel,
                    isLoading = false
                )
            }.collect { settings ->
                _state.update { current ->
                    settings.copy(
                        recognitionModelInstalled = current.recognitionModelInstalled,
                        recognitionModelBusy = current.recognitionModelBusy,
                        recognitionModelError = current.recognitionModelError,
                        kernelDiagnostic = current.kernelDiagnostic,
                        kernelDiagnosticRunning = current.kernelDiagnosticRunning
                    )
                }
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

    fun enableKernelWithConsent() {
        viewModelScope.launch {
            repository.setKernelConsent(true)
            repository.setKernelEnabled(true)
            _state.update { it.copy(kernelDiagnostic = null) }
        }
    }

    fun disableKernel() {
        viewModelScope.launch {
            repository.setKernelEnabled(false)
            repository.setKernelConsent(false)
            kernelService?.reset()
            _state.update {
                it.copy(
                    kernelDiagnostic = null,
                    kernelDiagnosticRunning = false
                )
            }
        }
    }

    fun runKernelDiagnostic() {
        val settings = _state.value.kernel
        val service = kernelService
        viewModelScope.launch {
            _state.update {
                it.copy(kernelDiagnosticRunning = true, kernelDiagnostic = null)
            }
            val report = if (service != null) {
                service.diagnostics(settings)
            } else {
                KernelDiagnosticReport(
                    available = false,
                    errorKind = KernelErrorKind.UNAVAILABLE,
                    message = "Math kernel is disabled"
                )
            }
            _state.update {
                it.copy(
                    kernelDiagnostic = report,
                    kernelDiagnosticRunning = false
                )
            }
        }
    }

    fun deleteRecognitionModel() {
        val service = recognitionService ?: return
        viewModelScope.launch {
            _state.update {
                it.copy(recognitionModelBusy = true, recognitionModelError = false)
            }
            runCatching { service.deleteModel() }
                .onSuccess {
                    _state.update {
                        it.copy(
                            recognitionModelInstalled = false,
                            recognitionModelBusy = false
                        )
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(recognitionModelBusy = false, recognitionModelError = true)
                    }
                }
        }
    }

    companion object {
        fun factory(
            repository: SettingsRepository,
            recognitionService: MathRecognitionService? = null,
            kernelService: KernelService? = null
        ) = viewModelFactory {
            initializer { SettingsViewModel(repository, recognitionService, kernelService) }
        }
    }
}
