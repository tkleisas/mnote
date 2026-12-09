package dev.mnote.app.ui.editor

import kotlin.test.assertEquals
import org.junit.Test

class PageViewStateTest {
    @Test
    fun `zoom steps and clamps`() {
        var view = PageViewState()

        view = view.zoomIn()
        assertEquals(1.25f, view.zoom)
        assertEquals(125, view.zoomPercent)

        repeat(20) { view = view.zoomIn() }
        assertEquals(PageViewState.MAX_ZOOM, view.zoom)

        repeat(20) { view = view.zoomOut() }
        assertEquals(PageViewState.MIN_ZOOM, view.zoom)
        assertEquals(0f, view.panX)
        assertEquals(0f, view.panY)
    }

    @Test
    fun `zoom changes reset pan`() {
        val view = PageViewState(zoom = 2f, panX = 10f, panY = -20f)

        assertEquals(0f, view.zoomIn().panX)
        assertEquals(0f, view.zoomIn().panY)
        assertEquals(0f, view.zoomOut().panX)
        assertEquals(0f, view.zoomOut().panY)
    }

    @Test
    fun `fit restores the fitted view`() {
        assertEquals(PageViewState(), PageViewState(zoom = 3f, panX = 4f, panY = 5f).fit())
    }
}
