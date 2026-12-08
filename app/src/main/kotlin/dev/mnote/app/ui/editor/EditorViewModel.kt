package dev.mnote.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.logging.AndroidAppLogger
import dev.mnote.app.logging.AppLogger
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val isLoading: Boolean = true,
    val notebookTitle: String = "",
    val page: Page? = null,
    val isSaving: Boolean = false,
    val error: EditorError? = null
)

enum class EditorError {
    LOAD_FAILED,
    SAVE_FAILED
}

class EditorViewModel(
    private val notebookId: NotebookId,
    private val repository: NotebookRepository,
    private val logger: AppLogger = AppLogger.None
) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val notebook = repository.getNotebook(notebookId)
                val page = repository.getFirstPage(notebookId)
                checkNotNull(notebook) { "Notebook ${notebookId.value} does not exist" }
                checkNotNull(page) { "Notebook ${notebookId.value} has no page" }
                notebook to page
            }.onSuccess { (notebook, page) ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        notebookTitle = notebook.title,
                        page = page
                    )
                }
            }.onFailure {
                _state.update {
                    it.copy(isLoading = false, error = EditorError.LOAD_FAILED)
                }
            }
        }
    }

    fun saveStrokes(strokes: List<NewInkStroke>) {
        val page = _state.value.page ?: return
        if (strokes.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            runCatching {
                repository.appendInkStrokes(page.id, strokes)
            }.onSuccess { saved ->
                _state.update { current ->
                    current.copy(
                        isSaving = false,
                        page = current.page?.let { currentPage ->
                            currentPage.copy(inkStrokes = currentPage.inkStrokes + saved)
                        }
                    )
                }
            }.onFailure { error ->
                logger.error("Failed to save ink strokes", error)
                _state.update {
                    it.copy(isSaving = false, error = EditorError.SAVE_FAILED)
                }
            }
        }
    }

    companion object {
        fun factory(notebookId: NotebookId, repository: NotebookRepository, logger: AppLogger = AndroidAppLogger) =
            viewModelFactory {
                initializer { EditorViewModel(notebookId, repository, logger) }
            }
    }
}
