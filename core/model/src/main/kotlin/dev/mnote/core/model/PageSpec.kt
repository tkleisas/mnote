package dev.mnote.core.model

/**
 * Physical page size in PDF points (1/72 inch).
 *
 * A4 is the default, but nothing in the model or renderer may assume it.
 */
data class PageSpec(val widthPt: Float, val heightPt: Float) {
    init {
        require(widthPt > 0f) { "Page width must be positive, was $widthPt" }
        require(heightPt > 0f) { "Page height must be positive, was $heightPt" }
    }

    val aspectRatio: Float
        get() = widthPt / heightPt

    companion object {
        val A4_PORTRAIT = PageSpec(widthPt = 595f, heightPt = 842f)
        val A4_LANDSCAPE = PageSpec(widthPt = 842f, heightPt = 595f)
        val SLIDE_16_10 = PageSpec(widthPt = 1280f, heightPt = 800f)
        val SLIDE_16_9 = PageSpec(widthPt = 1280f, heightPt = 720f)
    }
}

enum class PageTemplate {
    BLANK,
    DOTTED,
    GRID,
    LINED,
    AXES
}
