package dev.mnote.app.ui.editor

import dev.mnote.app.settings.PaletteSide

internal data class PaletteActions(
    val onExpandedChange: (Boolean) -> Unit,
    val ink: InkActions,
    val placement: PlacementActions,
    val history: HistoryActions
)

internal data class InkActions(
    val onToolSelected: (DrawingTool) -> Unit,
    val onColorSelected: (Int) -> Unit,
    val onSizeSelected: (Float) -> Unit
)

internal data class PlacementActions(
    val onEdgePlacement: (PaletteSide, Float) -> Unit,
    val onFreePlacement: (Float, Float) -> Unit
)

internal data class HistoryActions(val onUndo: () -> Unit, val onRedo: () -> Unit)
