package dev.mnote.app.ui.editor.ink

import androidx.compose.ui.geometry.Offset
import dev.mnote.core.model.ItemId

internal data class LassoSelection(
    val indices: Set<Int>,
    val bounds: PageBounds,
    val mathIds: Set<ItemId> = emptySet(),
    val imageIds: Set<ItemId> = emptySet(),
    val shapeIds: Set<ItemId> = emptySet(),
    val plotIds: Set<ItemId> = emptySet()
) {
    val hasNonInkObjects: Boolean
        get() = mathIds.isNotEmpty() || imageIds.isNotEmpty() ||
            shapeIds.isNotEmpty() || plotIds.isNotEmpty()

    val isEmpty: Boolean
        get() = indices.isEmpty() && !hasNonInkObjects
}

internal data class LassoState(
    val selection: LassoSelection? = null,
    val dragOffset: Offset = Offset.Zero,
    val rotationDegrees: Float = 0f,
    val scale: Float = 1f
)

internal data class LassoActions(
    val onSelectionChange: (LassoSelection?) -> Unit,
    val onDragOffsetChange: (Offset) -> Unit,
    val onRotationChange: (Float) -> Unit = {},
    val onScaleChange: (Float) -> Unit = {},
    val onTransform: (LassoSelection, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    val onScale: (LassoSelection, Float) -> Unit = { _, _ -> },
    val onDuplicate: (Set<Int>) -> Unit = {},
    val onRecognize: (Int) -> Unit = {},
    val onRecognizeFormula: (Set<Int>) -> Unit = {},
    val onDelete: (LassoSelection) -> Unit = {},
    val onGroup: (LassoSelection) -> Unit = {},
    val onUngroup: (LassoSelection) -> Unit = {},
    val onDrillIn: (ItemId) -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onDuplicateSelection: (LassoSelection) -> Unit = {},
    val onSetLocked: (LassoSelection, Boolean) -> Unit = { _, _ -> },
    val onHide: (LassoSelection) -> Unit = {},
    val onSetOpacity: (LassoSelection, Float) -> Unit = { _, _ -> }
)
