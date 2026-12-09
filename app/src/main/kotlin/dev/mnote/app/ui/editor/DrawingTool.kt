package dev.mnote.app.ui.editor

enum class DrawingTool {
    PEN,
    HIGHLIGHTER,
    ERASER,
    LASSO,
    PAN,
    SELECT,
    EDIT_POINTS,
    LINE,
    ARROW,
    RECTANGLE,
    ELLIPSE,
    CIRCLE,
    POLYGON,
    ARC,
    ANGLE,
    POINT,
    LABEL
}

val DrawingTool.isGeometryTool: Boolean
    get() = this == DrawingTool.SELECT || this in GeometryTools

val DrawingTool.isInkTool: Boolean
    get() = this == DrawingTool.PEN || this == DrawingTool.HIGHLIGHTER

val DrawingTool.isDragGeometryTool: Boolean
    get() = this in DragGeometryTools

val DrawingTool.isTapGeometryTool: Boolean
    get() = this in TapGeometryTools

val InkTools: List<DrawingTool> = listOf(
    DrawingTool.PEN,
    DrawingTool.HIGHLIGHTER,
    DrawingTool.ERASER,
    DrawingTool.LASSO,
    DrawingTool.PAN
)

val GeometryTools: List<DrawingTool> = listOf(
    DrawingTool.SELECT,
    DrawingTool.EDIT_POINTS,
    DrawingTool.LINE,
    DrawingTool.ARROW,
    DrawingTool.RECTANGLE,
    DrawingTool.ELLIPSE,
    DrawingTool.CIRCLE,
    DrawingTool.POLYGON,
    DrawingTool.ARC,
    DrawingTool.ANGLE,
    DrawingTool.POINT,
    DrawingTool.LABEL
)

private val DragGeometryTools = listOf(
    DrawingTool.LINE,
    DrawingTool.ARROW,
    DrawingTool.RECTANGLE,
    DrawingTool.ELLIPSE,
    DrawingTool.CIRCLE
)

private val TapGeometryTools = listOf(
    DrawingTool.POLYGON,
    DrawingTool.ARC,
    DrawingTool.ANGLE,
    DrawingTool.POINT,
    DrawingTool.LABEL
)

data class InkToolConfig(val tool: DrawingTool, val colorArgb: Int, val sizePt: Float)

const val DEFAULT_INK_COLOR: Int = 0xFF1A1A1A.toInt()
const val DEFAULT_INK_SIZE_PT: Float = 2.5f
const val HIGHLIGHTER_ALPHA: Float = 0.35f
const val HIGHLIGHTER_SIZE_MULTIPLIER: Float = 4f
const val ERASER_RADIUS_PT: Float = 12f
const val BRUSH_EPSILON_PT: Float = 0.1f
