package dev.mnote.app.ui.editor.ink

import androidx.compose.ui.geometry.Offset
import dev.mnote.core.model.ItemId

internal data class LassoSelection(val indices: Set<Int>, val bounds: PageBounds, val mathIds: Set<ItemId> = emptySet())

internal data class LassoState(
    val selection: LassoSelection? = null,
    val dragOffset: Offset = Offset.Zero,
    val rotationDegrees: Float = 0f
)

internal data class LassoActions(
    val onSelectionChange: (LassoSelection?) -> Unit,
    val onDragOffsetChange: (Offset) -> Unit,
    val onRotationChange: (Float) -> Unit = {},
    val onMove: (Set<Int>, Offset) -> Unit,
    val onDuplicate: (Set<Int>) -> Unit,
    val onRecognize: (Int) -> Unit,
    val onRecognizeFormula: (Set<Int>) -> Unit,
    val onDelete: (Set<Int>) -> Unit,
    val onDeleteMath: (Set<ItemId>) -> Unit = {},
    val onRotate: (Set<Int>, Float) -> Unit = { _, _ -> }
)
