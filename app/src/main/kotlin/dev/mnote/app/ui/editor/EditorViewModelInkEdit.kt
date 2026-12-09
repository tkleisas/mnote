package dev.mnote.app.ui.editor

import androidx.lifecycle.viewModelScope
import dev.mnote.app.ui.editor.ink.translateEncodedInput
import dev.mnote.core.model.NewInkStroke
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

private const val DUPLICATE_OFFSET_PT = 10f

internal fun EditorViewModel.duplicateStrokes(indices: Set<Int>) {
    val page = state.value.page ?: return
    val sources = indices.mapNotNull { page.inkStrokes.getOrNull(it) }
    if (sources.isEmpty()) return
    val newStrokes = sources.map { stroke ->
        NewInkStroke(
            input = translateEncodedInput(
                stroke.input,
                DUPLICATE_OFFSET_PT,
                DUPLICATE_OFFSET_PT
            ) ?: stroke.input,
            brush = stroke.brush
        )
    }

    viewModelScope.launch {
        runCatching { repository.appendInkStrokes(page.id, newStrokes) }
            .onSuccess { saved ->
                updateState { current ->
                    if (current.page?.id != page.id) return@updateState current
                    current.copy(
                        page = current.page.copy(
                            inkStrokes = current.page.inkStrokes + saved
                        ),
                        inkHistoryRevision = current.inkHistoryRevision + 1,
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (state.value.page?.id == page.id) {
                        history.record(PageEdit.Ink(StrokeEdit.Added(saved)))
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }
            .onFailure {
                updateState { it.copy(error = EditorError.SAVE_FAILED) }
            }
    }
}
