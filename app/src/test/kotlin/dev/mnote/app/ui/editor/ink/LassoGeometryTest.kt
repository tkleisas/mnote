package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.Point
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test

class LassoGeometryTest {
    private val square = listOf(
        Point(0f, 0f),
        Point(10f, 0f),
        Point(10f, 10f),
        Point(0f, 10f)
    )

    @Test
    fun `point containment uses the polygon interior`() {
        assertTrue(LassoGeometry.contains(square, Point(5f, 5f)))
        assertFalse(LassoGeometry.contains(square, Point(15f, 5f)))
        assertFalse(LassoGeometry.contains(square, Point(5f, -1f)))
    }

    @Test
    fun `a polyline is selected when any sampled point is inside`() {
        val crossing = listOf(Point(-5f, 5f), Point(5f, 5f))
        val outside = listOf(Point(20f, 20f), Point(30f, 30f))

        assertTrue(LassoGeometry.polylineSelected(crossing, square))
        assertFalse(LassoGeometry.polylineSelected(outside, square))
    }

    @Test
    fun `bounds enclose all points`() {
        val bounds = LassoGeometry.bounds(
            listOf(Point(4f, 8f), Point(1f, 2f), Point(9f, 6f))
        )

        assertNotNull(bounds)
        assertEquals(1f, bounds.left)
        assertEquals(2f, bounds.top)
        assertEquals(9f, bounds.right)
        assertEquals(8f, bounds.bottom)
    }
}
