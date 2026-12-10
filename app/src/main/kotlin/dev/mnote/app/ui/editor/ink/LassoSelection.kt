package dev.mnote.app.ui.editor.ink

import androidx.compose.ui.geometry.Offset

internal data class LassoSelection(val indices: Set<Int>, val bounds: PageBounds)

internal data class LassoState(val selection: LassoSelection? = null, val dragOffset: Offset = Offset.Zero)

internal data class LassoActions(
    val onSelectionChange: (LassoSelection?) -> Unit,
    val onDragOffsetChange: (Offset) -> Unit,
    val onMove: (Set<Int>, Offset) -> Unit,
    val onDuplicate: (Set<Int>) -> Unit,
    val onRecognize: (Int) -> Unit,
    val onRecognizeFormula: (Set<Int>) -> Unit,
    val onDelete: (Set<Int>) -> Unit
)
