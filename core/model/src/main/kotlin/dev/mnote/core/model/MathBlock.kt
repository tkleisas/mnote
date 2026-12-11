package dev.mnote.core.model

import java.time.Instant

/**
 * A positioned math block. [latex] is the source of truth; [svg] is the
 * renderer's cached vector representation used by screen, PDF, and presentation
 * output. [svgWidth]/[svgHeight] describe the cached SVG viewport.
 */
data class MathBlock(
    val id: ItemId,
    val z: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val latex: String,
    val svg: String,
    val svgWidth: Float,
    val svgHeight: Float,
    val createdAt: Instant,
    val sourceIds: Set<ItemId> = emptySet(),
    val rotationDegrees: Float = 0f
) {
    init {
        require(latex.isNotBlank()) { "Math LaTeX must not be blank" }
        require(svg.isNotBlank()) { "Math SVG cache must not be blank" }
        require(width > 0f && height > 0f) { "Math size must be positive" }
        require(svgWidth > 0f && svgHeight > 0f) { "Math SVG viewport must be positive" }
        require(rotationDegrees.isFinite()) { "Math rotation must be finite" }
    }
}

data class NewMathBlock(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val latex: String,
    val svg: String,
    val svgWidth: Float,
    val svgHeight: Float,
    val sourceIds: Set<ItemId> = emptySet(),
    val rotationDegrees: Float = 0f
) {
    init {
        require(latex.isNotBlank()) { "Math LaTeX must not be blank" }
        require(svg.isNotBlank()) { "Math SVG cache must not be blank" }
        require(width > 0f && height > 0f) { "Math size must be positive" }
        require(svgWidth > 0f && svgHeight > 0f) { "Math SVG viewport must be positive" }
        require(rotationDegrees.isFinite()) { "Math rotation must be finite" }
    }
}
