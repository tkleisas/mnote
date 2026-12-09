package dev.mnote.app.ui.editor

import androidx.lifecycle.viewModelScope
import dev.mnote.app.ui.editor.ink.pagePoints
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.ShapePoint
import dev.mnote.core.model.ShapeRecognition
import kotlin.math.max
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

private const val MIN_RECOGNIZED_STROKE_WIDTH_PT = 1.5f

@Suppress("ReturnCount")
internal fun EditorViewModel.recognizeStroke(index: Int) {
    val page = state.value.page ?: return
    val stroke = page.inkStrokes.getOrNull(index) ?: return
    val points = stroke.toInkStroke()
        ?.pagePoints()
        ?.map { ShapePoint(it.x, it.y) }
        ?: return
    val recognized = ShapeRecognition.recognize(points)
    if (recognized == null) {
        updateState { it.copy(error = EditorError.RECOGNITION_FAILED) }
        return
    }
    val shape = NewGeometryShape(
        kind = recognized.kind,
        points = recognized.points,
        style = GeometryStyle(
            strokeColorArgb = stroke.brush.colorArgb,
            strokeWidthPt = max(stroke.brush.sizePt, MIN_RECOGNIZED_STROKE_WIDTH_PT)
        )
    )

    viewModelScope.launch {
        runCatching {
            repository.replaceInkStrokesWithShape(page.id, setOf(stroke.id), shape)
        }.onSuccess { saved ->
            updateState { current ->
                if (current.page?.id != page.id) return@updateState current
                current.copy(
                    page = current.page.copy(
                        inkStrokes = current.page.inkStrokes.filterNot { it.id == stroke.id },
                        shapes = current.page.shapes + saved
                    ),
                    inkHistoryRevision = current.inkHistoryRevision + 1,
                    error = null
                )
            }
            historyMutex.withLock {
                if (state.value.page?.id == page.id) {
                    history.record(
                        PageEdit.Composite(
                            listOf(
                                PageEdit.Ink(StrokeEdit.Removed(listOf(stroke))),
                                PageEdit.ShapeAdded(saved)
                            )
                        )
                    )
                    syncHistoryState()
                }
            }
            invalidateThumbnail(page.id)
            presentation.notifyContentChanged()
        }.onFailure {
            updateState { it.copy(error = EditorError.SAVE_FAILED) }
        }
    }
}
