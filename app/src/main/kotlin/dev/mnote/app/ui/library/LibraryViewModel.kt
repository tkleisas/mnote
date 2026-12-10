package dev.mnote.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.archive.MnoteArchiveStore
import dev.mnote.app.archive.PdfImportStore
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val isLoading: Boolean = true,
    val notebooks: List<NotebookSummary> = emptyList(),
    val createdNotebookId: NotebookId? = null,
    val importedNotebookId: NotebookId? = null,
    val archiveStatus: ArchiveStatus = ArchiveStatus.IDLE,
    val error: LibraryError? = null
)

enum class LibraryError {
    LOAD_FAILED,
    CREATE_FAILED,
    DELETE_FAILED,
    RENAME_FAILED,
    ARCHIVE_FAILED
}

enum class ArchiveStatus {
    IDLE,
    IMPORTING,
    EXPORTING,
    IMPORT_SUCCESS,
    EXPORT_SUCCESS,
    PDF_IMPORTING,
    PDF_IMPORT_SUCCESS,
    IMPORT_FAILED,
    EXPORT_FAILED,
    PDF_IMPORT_FAILED
}

class LibraryViewModel(
    private val repository: NotebookRepository,
    private val settingsRepository: SettingsRepository,
    private val archiveStore: MnoteArchiveStore? = null,
    private val pdfImportStore: PdfImportStore? = null
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            runCatching { repository.maintainImageAssets() }
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            runCatching { repository.listNotebooks() }
                .onSuccess { notebooks ->
                    _state.update {
                        it.copy(isLoading = false, notebooks = notebooks)
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(isLoading = false, error = LibraryError.LOAD_FAILED)
                    }
                }
        }
    }

    fun createNotebook(title: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(error = null) }
            runCatching {
                val setup = settingsRepository.currentPageSetup()
                val template = settingsRepository.currentPageTemplate()
                repository.createNotebook(
                    title = cleanTitle,
                    spec = setup.spec,
                    template = template
                )
            }.onSuccess { created ->
                val summary = NotebookSummary(
                    id = created.notebook.id,
                    title = created.notebook.title,
                    updatedAt = created.notebook.updatedAt
                )
                _state.update {
                    it.copy(
                        notebooks = listOf(summary) + it.notebooks,
                        createdNotebookId = created.notebook.id
                    )
                }
            }.onFailure {
                _state.update { it.copy(error = LibraryError.CREATE_FAILED) }
            }
        }
    }

    fun renameNotebook(id: NotebookId, title: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return

        viewModelScope.launch {
            runCatching { repository.renameNotebook(id, cleanTitle) }
                .onSuccess {
                    _state.update { current ->
                        current.copy(
                            notebooks = current.notebooks.map { notebook ->
                                if (notebook.id == id) {
                                    notebook.copy(title = cleanTitle)
                                } else {
                                    notebook
                                }
                            },
                            error = null
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(error = LibraryError.RENAME_FAILED) }
                }
        }
    }

    fun deleteNotebook(id: NotebookId) {
        viewModelScope.launch {
            runCatching { repository.deleteNotebook(id) }
                .onSuccess {
                    _state.update { current ->
                        current.copy(
                            notebooks = current.notebooks.filterNot { it.id == id },
                            error = null
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(error = LibraryError.DELETE_FAILED) }
                }
        }
    }

    fun consumeCreatedNotebook() {
        _state.update { it.copy(createdNotebookId = null) }
    }

    fun consumeImportedNotebook() {
        _state.update { it.copy(importedNotebookId = null) }
    }

    fun consumeArchiveStatus() {
        _state.update { it.copy(archiveStatus = ArchiveStatus.IDLE) }
    }

    fun exportArchive(notebookId: NotebookId, destination: Uri) {
        val store = archiveStore ?: return
        viewModelScope.launch {
            _state.update { it.copy(archiveStatus = ArchiveStatus.EXPORTING, error = null) }
            runCatching { store.export(notebookId, destination) }
                .onSuccess {
                    _state.update { it.copy(archiveStatus = ArchiveStatus.EXPORT_SUCCESS) }
                }
                .onFailure {
                    _state.update { it.copy(archiveStatus = ArchiveStatus.EXPORT_FAILED) }
                }
        }
    }

    fun importArchive(source: Uri) {
        val store = archiveStore ?: return
        viewModelScope.launch {
            _state.update { it.copy(archiveStatus = ArchiveStatus.IMPORTING, error = null) }
            runCatching { store.import(source) }
                .onSuccess { summary ->
                    _state.update { current ->
                        current.copy(
                            notebooks = listOf(summary) +
                                current.notebooks.filterNot { it.id == summary.id },
                            importedNotebookId = summary.id,
                            archiveStatus = ArchiveStatus.IMPORT_SUCCESS
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(archiveStatus = ArchiveStatus.IMPORT_FAILED) }
                }
        }
    }

    fun importPdf(source: Uri) {
        val store = pdfImportStore ?: return
        viewModelScope.launch {
            _state.update { it.copy(archiveStatus = ArchiveStatus.PDF_IMPORTING, error = null) }
            runCatching { store.import(source) }
                .onSuccess { summary ->
                    _state.update { current ->
                        current.copy(
                            notebooks = listOf(summary) +
                                current.notebooks.filterNot { it.id == summary.id },
                            importedNotebookId = summary.id,
                            archiveStatus = ArchiveStatus.PDF_IMPORT_SUCCESS
                        )
                    }
                }
                .onFailure {
                    _state.update { it.copy(archiveStatus = ArchiveStatus.PDF_IMPORT_FAILED) }
                }
        }
    }

    companion object {
        fun factory(
            repository: NotebookRepository,
            settingsRepository: SettingsRepository,
            archiveStore: MnoteArchiveStore,
            pdfImportStore: PdfImportStore
        ) = viewModelFactory {
            initializer {
                LibraryViewModel(
                    repository = repository,
                    settingsRepository = settingsRepository,
                    archiveStore = archiveStore,
                    pdfImportStore = pdfImportStore
                )
            }
        }
    }
}
