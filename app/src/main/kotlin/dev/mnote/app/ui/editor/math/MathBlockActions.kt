package dev.mnote.app.ui.editor.math

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock

internal data class MathBlockActions(
    val onEdit: (MathBlock) -> Unit = {},
    val onMove: (ItemId, Float, Float) -> Unit = { _, _, _ -> },
    val onDelete: (MathBlock) -> Unit = {}
)
