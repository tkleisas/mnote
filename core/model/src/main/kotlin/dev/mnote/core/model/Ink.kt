package dev.mnote.core.model

import java.time.Instant

/**
 * Renderer-agnostic brush description. [sizePt] and [epsilon] use page points,
 * matching the coordinate system of [InkStroke.input].
 */
data class BrushSpec(
    val colorArgb: Int = DEFAULT_INK_COLOR,
    val sizePt: Float = DEFAULT_PEN_SIZE_PT,
    val epsilon: Float = DEFAULT_EPSILON_PT,
    val family: BrushFamilyId = BrushFamilyId.PRESSURE_PEN
) {
    init {
        require(sizePt > 0f) { "Brush size must be positive, was $sizePt" }
        require(epsilon > 0f) { "Brush epsilon must be positive, was $epsilon" }
        require(epsilon <= sizePt) { "Brush epsilon must not exceed its size" }
    }

    companion object {
        const val DEFAULT_INK_COLOR: Int = 0xFF1A1A1A.toInt()
        const val DEFAULT_PEN_SIZE_PT: Float = 2.5f
        const val DEFAULT_EPSILON_PT: Float = 0.1f
    }
}

enum class BrushFamilyId {
    PRESSURE_PEN,
    HIGHLIGHTER
}

/**
 * A persisted ink stroke.
 *
 * [input] is the opaque, versioned Ink `StrokeInputBatch` encoding in page
 * coordinates. The model does not interpret it; the rendering layer does.
 */
data class InkStroke(val id: ItemId, val z: Int, val input: ByteArray, val brush: BrushSpec, val createdAt: Instant) {
    init {
        require(z >= 0) { "Stroke z-index must not be negative, was $z" }
        require(input.isNotEmpty()) { "Stroke input must not be empty" }
    }
}

data class NewInkStroke(val input: ByteArray, val brush: BrushSpec) {
    init {
        require(input.isNotEmpty()) { "Stroke input must not be empty" }
    }
}
