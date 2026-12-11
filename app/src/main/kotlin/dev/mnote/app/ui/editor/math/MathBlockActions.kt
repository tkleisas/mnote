package dev.mnote.app.ui.editor.math

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock

internal enum class MathBlockInteraction { EDIT, MOVE }

internal data class MathBlockActions(
    val onEdit: (MathBlock) -> Unit = {},
    val onMove: (ItemId, Float, Float) -> Unit = { _, _, _ -> },
    val onResize: (ItemId, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    val onRotate: (ItemId, Float) -> Unit = { _, _ -> },
    val onDelete: (MathBlock) -> Unit = {}
)
