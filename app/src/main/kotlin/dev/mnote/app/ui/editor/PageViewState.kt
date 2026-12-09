package dev.mnote.app.ui.editor

import kotlin.math.roundToInt

data class PageViewState(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    val zoomPercent: Int
        get() = (zoom * PERCENT).roundToInt()

    fun zoomIn(): PageViewState = copy(
        zoom = (zoom + ZOOM_STEP).coerceAtMost(MAX_ZOOM),
        panX = 0f,
        panY = 0f
    )

    fun zoomOut(): PageViewState {
        val next = (zoom - ZOOM_STEP).coerceAtLeast(MIN_ZOOM)
        return if (next == MIN_ZOOM) {
            PageViewState()
        } else {
            copy(zoom = next, panX = 0f, panY = 0f)
        }
    }

    fun fit(): PageViewState = PageViewState()

    companion object {
        private const val PERCENT = 100f
        const val MIN_ZOOM: Float = 1f
        const val MAX_ZOOM: Float = 4f
        const val ZOOM_STEP: Float = 0.25f
    }
}
