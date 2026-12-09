package dev.mnote.app.ui.editor.geometry

import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.ShapePoint

internal data class GeometryActions(
    val onInsert: (NewGeometryShape) -> Unit = {},
    val onUpdate: (GeometryShape) -> Unit = {},
    val onDelete: (GeometryShape) -> Unit = {},
    val onDuplicate: (GeometryShape) -> Unit = {},
    val onLabel: (ShapePoint) -> Unit = {},
    val onEditLabel: (GeometryShape) -> Unit = {}
)

internal data class GeometryLayerOptions(
    val toolConfig: InkToolConfig,
    val snapEnabled: Boolean,
    val fillShapes: Boolean,
    val showMeasurements: Boolean = true,
    val showGuides: Boolean = false,
    val actions: GeometryActions = GeometryActions()
)
