package dev.mnote.app.ui.editor.plot

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.PlotBlock

internal enum class PlotBlockInteraction { EDIT, MOVE }

internal data class PlotBlockActions(
    val onMove: (ItemId, Float, Float) -> Unit = { _, _, _ -> },
    val onResize: (ItemId, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    val onRotate: (ItemId, Float) -> Unit = { _, _ -> },
    val onDelete: (PlotBlock) -> Unit = {},
    val onEditStyle: (PlotBlock) -> Unit = {},
    val onDuplicate: (PlotBlock) -> Unit = {}
)
