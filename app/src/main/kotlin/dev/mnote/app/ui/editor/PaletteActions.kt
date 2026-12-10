package dev.mnote.app.ui.editor

import dev.mnote.app.settings.PaletteSide

internal data class PaletteActions(
    val onExpandedChange: (Boolean) -> Unit,
    val ink: InkActions,
    val geometry: GeometryPaletteActions,
    val formula: FormulaPaletteActions,
    val placement: PlacementActions,
    val history: HistoryActions,
    val zoom: ZoomActions
)

internal data class GeometryPaletteActions(
    val onSnapEnabledChange: (Boolean) -> Unit,
    val onFillShapesChange: (Boolean) -> Unit,
    val onMeasurementsChange: (Boolean) -> Unit,
    val onGuidesChange: (Boolean) -> Unit
)

internal data class FormulaPaletteActions(val onEnabledChange: (Boolean) -> Unit)

internal data class ZoomActions(val onZoomIn: () -> Unit, val onZoomOut: () -> Unit, val onFit: () -> Unit)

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
