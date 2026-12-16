package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewInkStroke
import dev.mnote.present.server.LiveInkEvent

internal data class InkCallbacks(
    val onStrokesFinished: (List<NewInkStroke>) -> Unit,
    val onErase: (List<ByteArray>) -> Unit,
    val onEraseShapes: (Set<ItemId>) -> Unit,
    val onMoveStrokes: (Map<ItemId, ByteArray>) -> Unit,
    val onRotateStrokes: (Map<ItemId, ByteArray>) -> Unit,
    val onTransformSelection: (LassoSelection, Float, Float, Float) -> Unit,
    val onScaleSelection: (LassoSelection, Float) -> Unit,
    val onDuplicateSelection: (LassoSelection) -> Unit,
    val onSetLocked: (LassoSelection, Boolean) -> Unit,
    val onHideSelection: (LassoSelection) -> Unit,
    val onSetOpacity: (LassoSelection, Float) -> Unit,
    val onShowHidden: () -> Unit,
    val onDeleteSelection: (LassoSelection) -> Unit,
    val onGroupSelection: (LassoSelection) -> Unit,
    val onUngroupSelection: (LassoSelection) -> Unit,
    val onDuplicateStrokes: (Set<Int>) -> Unit,
    val onRecognizeStroke: (Int) -> Unit,
    val onRecognizeFormula: (Set<Int>) -> Unit,
    val onDeleteMath: (Set<ItemId>) -> Unit,
    val onLiveInk: (LiveInkEvent) -> Unit,
    val onLaser: (Float, Float, Boolean) -> Unit
)
