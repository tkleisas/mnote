package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.Point
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeHitTesterTest {
    private val line = listOf(Point(10f, 10f), Point(50f, 50f))

    @Test
    fun `point inside the eraser radius hits`() {
        assertTrue(isPointNearPolyline(line, Point(30f, 30f), radius = 20f))
    }

    @Test
    fun `point outside the eraser radius misses`() {
        assertFalse(isPointNearPolyline(line, Point(30f, 70f), radius = 20f))
    }

    @Test
    fun `empty strokes never hit`() {
        assertFalse(isPointNearPolyline(emptyList(), Point(0f, 0f), radius = 20f))
    }
}
