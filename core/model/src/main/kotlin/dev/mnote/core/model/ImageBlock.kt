package dev.mnote.core.model

import java.time.Instant

/**
 * A raster image placed on a page. The bytes are PNG data. Imported PDF pages
 * are represented as one image block covering the page, so annotations keep the
 * usual ink/math/shape layering while the original page remains visible.
 */
data class ImageBlock(
    val id: ItemId,
    val z: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val png: ByteArray,
    val createdAt: Instant,
    val rotationDegrees: Float = 0f
) {
    init {
        require(z >= 0) { "Image z-index must not be negative" }
        validateImage(x, y, width, height, png)
        require(rotationDegrees.isFinite()) { "Image rotation must be finite" }
    }
}

data class NewImageBlock(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val png: ByteArray,
    val rotationDegrees: Float = 0f
) {
    init {
        validateImage(x, y, width, height, png)
        require(rotationDegrees.isFinite()) { "Image rotation must be finite" }
    }
}

private fun validateImage(x: Float, y: Float, width: Float, height: Float, png: ByteArray) {
    require(x.isFinite() && y.isFinite()) { "Image position must be finite" }
    require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
        "Image size must be positive"
    }
    require(png.isNotEmpty()) { "Image data must not be empty" }
}
