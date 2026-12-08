package dev.mnote.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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

class EditorViewModel(private val notebookId: NotebookId, private val repository: NotebookRepository) : ViewModel() {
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

    fun saveStroke(stroke: NewInkStroke) {
        val page = _state.value.page ?: return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            runCatching {
                repository.appendInkStroke(page.id, stroke)
            }.onSuccess { saved ->
                _state.update { current ->
                    current.copy(
                        isSaving = false,
                        page = current.page?.let { page ->
                            page.copy(inkStrokes = page.inkStrokes + saved)
                        }
                    )
                }
            }.onFailure {
                _state.update {
                    it.copy(isSaving = false, error = EditorError.SAVE_FAILED)
                }
            }
        }
    }

    companion object {
        fun factory(notebookId: NotebookId, repository: NotebookRepository) = viewModelFactory {
            initializer { EditorViewModel(notebookId, repository) }
        }
    }
}
