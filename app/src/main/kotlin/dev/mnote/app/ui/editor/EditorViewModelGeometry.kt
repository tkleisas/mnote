package dev.mnote.app.ui.editor

import androidx.lifecycle.viewModelScope
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.ShapePoint
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal fun EditorViewModel.insertGeometryShape(shape: NewGeometryShape) {
    val page = state.value.page ?: return
    viewModelScope.launch {
        runCatching { repository.appendGeometryShape(page.id, shape) }
            .onSuccess { saved ->
                updateState { current ->
                    if (current.page?.id != page.id) return@updateState current
                    current.copy(
                        page = current.page.copy(shapes = current.page.shapes + saved),
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (state.value.page?.id == page.id) {
                        history.record(PageEdit.ShapeAdded(saved))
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

internal fun EditorViewModel.insertGeometryLabel(anchor: ShapePoint, text: String) {
    val current = state.value
    insertGeometryShape(
        NewGeometryShape(
            kind = GeometryKind.LABEL,
            points = listOf(anchor),
            style = GeometryStyle(
                strokeColorArgb = current.inkColorArgb,
                strokeWidthPt = current.inkSizePt
            ),
            text = text
        )
    )
}

internal fun EditorViewModel.updateGeometryShape(shape: GeometryShape) {
    val page = state.value.page ?: return
    val previous = page.shapes.firstOrNull { it.id == shape.id }
    if (previous == null || previous == shape) return
    viewModelScope.launch {
        runCatching { repository.updateGeometryShape(page.id, shape) }
            .onSuccess {
                updateState { current ->
                    if (current.page?.id != page.id) return@updateState current
                    current.copy(
                        page = current.page.copy(
                            shapes = current.page.shapes.map {
                                if (it.id == shape.id) shape else it
                            }
                        ),
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (state.value.page?.id == page.id) {
                        history.record(PageEdit.ShapeUpdated(previous, shape))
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

internal fun EditorViewModel.deleteGeometryShape(shape: GeometryShape) {
    val page = state.value.page ?: return
    viewModelScope.launch {
        runCatching { repository.deleteGeometryShape(page.id, shape.id) }
            .onSuccess {
                updateState { current ->
                    if (current.page?.id != page.id) return@updateState current
                    current.copy(
                        page = current.page.copy(
                            shapes = current.page.shapes.filterNot { it.id == shape.id }
                        ),
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (state.value.page?.id == page.id) {
                        history.record(PageEdit.ShapeRemoved(shape))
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

private const val GEOMETRY_DUPLICATE_OFFSET_PT = 10f

internal fun EditorViewModel.duplicateGeometryShape(shape: GeometryShape) {
    insertGeometryShape(
        NewGeometryShape(
            kind = shape.kind,
            points = shape.points.map {
                ShapePoint(
                    it.x + GEOMETRY_DUPLICATE_OFFSET_PT,
                    it.y + GEOMETRY_DUPLICATE_OFFSET_PT
                )
            },
            style = shape.style,
            text = shape.text,
            rotationDegrees = shape.rotationDegrees
        )
    )
}

internal fun EditorViewModel.eraseGeometryShapes(shapeIds: Set<ItemId>) {
    val page = state.value.page ?: return
    val removed = page.shapes.filter { it.id in shapeIds }
    if (removed.isEmpty()) return
    viewModelScope.launch {
        runCatching { repository.deleteGeometryShapes(page.id, shapeIds) }
            .onSuccess {
                updateState { current ->
                    if (current.page?.id != page.id) return@updateState current
                    current.copy(
                        page = current.page.copy(
                            shapes = current.page.shapes.filterNot { it.id in shapeIds }
                        ),
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (state.value.page?.id == page.id) {
                        history.record(
                            PageEdit.Composite(
                                removed.map { PageEdit.ShapeRemoved(it) }
                            )
                        )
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

internal fun EditorViewModel.setSnapEnabled(enabled: Boolean) {
    updateState { it.copy(snapEnabled = enabled) }
}

internal fun EditorViewModel.setFillShapes(enabled: Boolean) {
    updateState { it.copy(fillShapes = enabled) }
}

internal fun EditorViewModel.setShowMeasurements(enabled: Boolean) {
    updateState { it.copy(showMeasurements = enabled) }
}

internal fun EditorViewModel.setShowGuides(enabled: Boolean) {
    updateState { it.copy(showGuides = enabled) }
}
