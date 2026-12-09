package dev.mnote.core.model

import java.time.Instant
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class GeometrySnappingTest {
    private val style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f)

    private fun line(start: ShapePoint, end: ShapePoint) = GeometryShape(
        id = ItemId("line"),
        z = 0,
        kind = GeometryKind.LINE,
        points = listOf(start, end),
        style = style,
        createdAt = Instant.EPOCH
    )

    @Test
    fun `nearest construction point wins before grid snapping`() {
        val candidate = ShapePoint(50f, 50f)
        val snapped = GeometrySnapping.snapPoint(
            raw = ShapePoint(54f, 52f),
            candidates = listOf(candidate),
            options = GeometrySnapOptions()
        )

        assertEquals(candidate, snapped)
    }

    @Test
    fun `grid snapping rounds to the configured step`() {
        val snapped = GeometrySnapping.snapPoint(
            raw = ShapePoint(19f, 21f),
            candidates = emptyList(),
            options = GeometrySnapOptions(gridStepPt = 10f)
        )

        assertEquals(20f, snapped.x)
        assertEquals(20f, snapped.y)
        assertEquals(
            ShapePoint(3f, 4f),
            GeometrySnapping.snapToGrid(ShapePoint(3f, 4f), step = 0f)
        )
    }

    @Test
    fun `segment ends snap to horizontal and vertical directions`() {
        val start = ShapePoint(0f, 0f)
        val snapped = GeometrySnapping.snapSegmentEnd(
            start = start,
            raw = ShapePoint(100f, 3.5f),
            candidates = emptyList(),
            options = GeometrySnapOptions(snapToGrid = false)
        )

        assertEquals(0f, snapped.y, 0.001f)
        assertTrue(abs(snapped.x - 100f) < 1f)
    }

    @Test
    fun `angle snapping ignores directions far from a step`() {
        val start = ShapePoint(0f, 0f)
        val raw = ShapePoint(10f, 2f)
        val options = GeometrySnapOptions(
            snapToGrid = false,
            angleToleranceDegrees = 1f
        )

        assertNull(GeometrySnapping.snapToAngle(start, raw, options))
        assertNotNull(
            GeometrySnapping.snapToAngle(start, raw, options.copy(angleToleranceDegrees = 15f))
        )
    }

    @Test
    fun `arc ends preserve the radius while snapping relative to the start`() {
        val center = ShapePoint(0f, 0f)
        val start = ShapePoint(10f, 0f)
        val snapped = GeometrySnapping.snapArcEnd(
            center = center,
            start = start,
            raw = ShapePoint(0.5f, 10f),
            options = GeometrySnapOptions()
        )

        assertEquals(10f, GeometryMath.distance(center, snapped), 0.001f)
        assertEquals(90f, GeometryMath.segmentAngleDegrees(center, snapped), 0.001f)
    }

    @Test
    fun `angle snapping is relative to the first arm`() {
        val vertex = ShapePoint(0f, 0f)
        val reference = ShapePoint(10f, 0f)
        val snapped = GeometrySnapping.snapAngleFromReference(
            vertex = vertex,
            reference = reference,
            raw = ShapePoint(5f, 10f),
            options = GeometrySnapOptions()
        )

        assertNotNull(snapped)
        assertEquals(
            60f,
            GeometryMath.angleDegrees(vertex, reference, snapped),
            0.5f
        )
    }

    @Test
    fun `candidate points include shape vertices and intersections`() {
        val horizontal = line(ShapePoint(0f, 5f), ShapePoint(10f, 5f))
        val vertical = line(ShapePoint(5f, 0f), ShapePoint(5f, 10f))

        val candidates = GeometrySnapping.candidatePoints(listOf(horizontal, vertical))

        assertTrue(candidates.contains(ShapePoint(0f, 5f)))
        val intersection = candidates.firstOrNull {
            abs(it.x - 5f) < 0.001f && abs(it.y - 5f) < 0.001f
        }
        assertNotNull(intersection)
        assertTrue(
            GeometrySnapping.candidatePoints(
                listOf(horizontal, vertical),
                GeometrySnapOptions(snapToPoints = false, snapToIntersections = false)
            ).isEmpty()
        )
    }

    @Test
    fun `angular distance wraps around the circle`() {
        assertEquals(10f, GeometrySnapping.angularDistance(355f, 5f), 0.001f)
        assertEquals(20f, GeometrySnapping.angularDistance(10f, 350f), 0.001f)
    }
}
