package dev.mnote.app.ui.editor

enum class DrawingTool {
    PEN,
    HIGHLIGHTER,
    ERASER,
    LASSO,
    PAN
}

data class InkToolConfig(val tool: DrawingTool, val colorArgb: Int, val sizePt: Float)

const val DEFAULT_INK_COLOR: Int = 0xFF1A1A1A.toInt()
const val DEFAULT_INK_SIZE_PT: Float = 2.5f
const val HIGHLIGHTER_ALPHA: Float = 0.35f
const val HIGHLIGHTER_SIZE_MULTIPLIER: Float = 4f
const val ERASER_RADIUS_PT: Float = 12f
const val BRUSH_EPSILON_PT: Float = 0.1f
