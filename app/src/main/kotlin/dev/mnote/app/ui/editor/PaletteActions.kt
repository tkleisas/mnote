package dev.mnote.app.ui.editor

import dev.mnote.app.settings.PaletteSide

internal data class PaletteActions(
    val onExpandedChange: (Boolean) -> Unit,
    val onToolSelected: (DrawingTool) -> Unit,
    val onColorSelected: (Int) -> Unit,
    val onSizeSelected: (Float) -> Unit,
    val onEdgePlacement: (PaletteSide, Float) -> Unit,
    val onFreePlacement: (Float, Float) -> Unit
)
