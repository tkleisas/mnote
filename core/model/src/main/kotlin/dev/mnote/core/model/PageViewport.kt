package dev.mnote.core.model

data class Point(val x: Float, val y: Float)

/**
 * Maps page points to screen pixels and back. [offsetX]/[offsetY] centre the
 * scaled page inside the container.
 */
data class PageViewport(val scale: Float, val offsetX: Float, val offsetY: Float) {
    init {
        require(scale > 0f) { "Viewport scale must be positive, was $scale" }
    }

    fun pageToScreen(pagePoint: Point): Point =
        Point(x = offsetX + pagePoint.x * scale, y = offsetY + pagePoint.y * scale)

    fun screenToPage(screenPoint: Point): Point =
        Point(x = (screenPoint.x - offsetX) / scale, y = (screenPoint.y - offsetY) / scale)

    companion object {
        fun fit(
            spec: PageSpec,
            containerWidthPx: Float,
            containerHeightPx: Float,
            paddingPx: Float = 0f
        ): PageViewport {
            require(containerWidthPx > 0f) { "Container width must be positive" }
            require(containerHeightPx > 0f) { "Container height must be positive" }
            require(paddingPx >= 0f) { "Padding must not be negative" }

            val availableWidth = (containerWidthPx - paddingPx * 2f).coerceAtLeast(1f)
            val availableHeight = (containerHeightPx - paddingPx * 2f).coerceAtLeast(1f)
            val scale = minOf(availableWidth / spec.widthPt, availableHeight / spec.heightPt)
            val scaledWidth = spec.widthPt * scale
            val scaledHeight = spec.heightPt * scale

            return PageViewport(
                scale = scale,
                offsetX = (containerWidthPx - scaledWidth) / 2f,
                offsetY = (containerHeightPx - scaledHeight) / 2f
            )
        }
    }
}
