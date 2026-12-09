package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class GeometryShapeTest {
    private val style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f)
    private val now: Instant = Instant.parse("2026-12-09T17:00:00Z")

    private fun shape(kind: GeometryKind, points: List<ShapePoint>, text: String? = null) = GeometryShape(
        id = ItemId("shape"),
        z = 0,
        kind = kind,
        points = points,
        style = style,
        text = text,
        createdAt = now
    )

    private fun newShape(kind: GeometryKind, points: List<ShapePoint>, text: String? = null) =
        NewGeometryShape(kind = kind, points = points, style = style, text = text)

    @Test
    fun `all geometry kinds accept valid construction data`() {
        val valid = listOf(
            shape(GeometryKind.LINE, listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))),
            shape(GeometryKind.ARROW, listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))),
            shape(GeometryKind.RECTANGLE, listOf(ShapePoint(0f, 0f), ShapePoint(10f, 5f))),
            shape(GeometryKind.ELLIPSE, listOf(ShapePoint(0f, 0f), ShapePoint(10f, 5f))),
            shape(GeometryKind.CIRCLE, listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f))),
            shape(
                GeometryKind.POLYGON,
                listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f), ShapePoint(0f, 5f))
            ),
            shape(
                GeometryKind.ARC,
                listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f), ShapePoint(0f, 5f))
            ),
            shape(
                GeometryKind.ANGLE,
                listOf(ShapePoint(5f, 0f), ShapePoint(0f, 0f), ShapePoint(0f, 5f))
            ),
            shape(GeometryKind.POINT, listOf(ShapePoint(1f, 2f))),
            shape(GeometryKind.LABEL, listOf(ShapePoint(1f, 2f)), text = "A")
        )

        valid.forEach { assertEquals(it.kind, it.kind) }
        assertEquals("A", valid.last().text)
        assertNotNull(newShape(GeometryKind.LABEL, listOf(ShapePoint(0f, 0f)), "B"))
    }

    @Test
    fun `invalid geometry is rejected`() {
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.LINE, listOf(ShapePoint(0f, 0f), ShapePoint(0f, 0f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.RECTANGLE, listOf(ShapePoint(0f, 0f), ShapePoint(0f, 5f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.ELLIPSE, listOf(ShapePoint(0f, 0f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.CIRCLE, listOf(ShapePoint(0f, 0f), ShapePoint(0f, 0f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.POLYGON, listOf(ShapePoint(0f, 0f), ShapePoint(1f, 1f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(
                GeometryKind.ARC,
                listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f), ShapePoint(5f, 0f))
            )
        }
        shouldThrow<IllegalArgumentException> {
            shape(
                GeometryKind.ANGLE,
                listOf(ShapePoint(0f, 0f), ShapePoint(0f, 0f), ShapePoint(0f, 5f))
            )
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.POINT, listOf(ShapePoint(0f, 0f), ShapePoint(1f, 1f)))
        }
        shouldThrow<IllegalArgumentException> {
            shape(GeometryKind.LABEL, listOf(ShapePoint(0f, 0f)), text = " ")
        }
        shouldThrow<IllegalArgumentException> {
            GeometryStyle(strokeColorArgb = 0, strokeWidthPt = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            ShapePoint(Float.NaN, 0f)
        }
        shouldThrow<IllegalArgumentException> {
            shape(
                GeometryKind.POINT,
                listOf(ShapePoint(0f, 0f))
            ).copy(z = -1)
        }
    }

    @Test
    fun `bounds and segments follow each shape type`() {
        val rectangle = shape(
            GeometryKind.RECTANGLE,
            listOf(ShapePoint(10f, 5f), ShapePoint(0f, 0f))
        )
        val rectangleBounds = GeometryMath.bounds(rectangle)
        assertEquals(0f, rectangleBounds.left)
        assertEquals(10f, rectangleBounds.right)
        assertEquals(4, GeometryMath.segments(rectangle).size)
        assertEquals(4, GeometryMath.rectangleCorners(rectangle.points).size)

        val circle = shape(
            GeometryKind.CIRCLE,
            listOf(ShapePoint(10f, 10f), ShapePoint(15f, 10f))
        )
        assertEquals(10f, GeometryMath.bounds(circle).width)

        val polygon = shape(
            GeometryKind.POLYGON,
            listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f), ShapePoint(0f, 5f))
        )
        assertEquals(3, GeometryMath.segments(polygon).size)

        val angle = shape(
            GeometryKind.ANGLE,
            listOf(ShapePoint(5f, 0f), ShapePoint(0f, 0f), ShapePoint(0f, 5f))
        )
        assertEquals(2, GeometryMath.segments(angle).size)

        val label = shape(GeometryKind.LABEL, listOf(ShapePoint(20f, 20f)), text = "Hello")
        assertTrue(GeometryMath.bounds(label).contains(ShapePoint(20f, 20f)))
        assertTrue(GeometryMath.bounds(label).width > 20f)
    }

    @Test
    fun `hit distances cover lines circles ellipses arcs points and labels`() {
        val line = shape(
            GeometryKind.LINE,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))
        )
        assertEquals(2f, GeometryMath.distanceTo(ShapePoint(5f, 2f), line), 0.001f)

        val circle = shape(
            GeometryKind.CIRCLE,
            listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f))
        )
        assertEquals(2f, GeometryMath.distanceTo(ShapePoint(7f, 0f), circle), 0.001f)

        val ellipse = shape(
            GeometryKind.ELLIPSE,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 20f))
        )
        assertTrue(GeometryMath.distanceTo(ShapePoint(0f, 10f), ellipse) < 0.2f)

        val arc = shape(
            GeometryKind.ARC,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f), ShapePoint(0f, 10f))
        )
        assertTrue(GeometryMath.distanceTo(ShapePoint(10f, 0f), arc) < 0.2f)
        assertTrue(GeometryMath.distanceTo(ShapePoint(-10f, 0f), arc) > 5f)

        val point = shape(GeometryKind.POINT, listOf(ShapePoint(2f, 2f)))
        assertEquals(3f, GeometryMath.distanceTo(ShapePoint(5f, 2f), point), 0.001f)

        val label = shape(GeometryKind.LABEL, listOf(ShapePoint(10f, 10f)), text = "A")
        assertEquals(0f, GeometryMath.distanceTo(ShapePoint(10f, 10f), label), 0.001f)
    }

    @Test
    fun `closed shapes expose interior hit testing for fill selection`() {
        val rectangle = shape(
            GeometryKind.RECTANGLE,
            listOf(ShapePoint(0f, 0f), ShapePoint(20f, 10f))
        )
        assertTrue(GeometryMath.containsFill(ShapePoint(10f, 5f), rectangle))
        assertTrue(!GeometryMath.containsFill(ShapePoint(30f, 5f), rectangle))

        val circle = shape(
            GeometryKind.CIRCLE,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))
        )
        assertTrue(GeometryMath.containsFill(ShapePoint(5f, 0f), circle))
        assertTrue(!GeometryMath.containsFill(ShapePoint(11f, 0f), circle))

        val ellipse = shape(
            GeometryKind.ELLIPSE,
            listOf(ShapePoint(0f, 0f), ShapePoint(20f, 10f))
        )
        assertTrue(GeometryMath.containsFill(ShapePoint(10f, 5f), ellipse))
        assertTrue(!GeometryMath.containsFill(ShapePoint(0f, 10f), ellipse))

        val triangle = shape(
            GeometryKind.POLYGON,
            listOf(ShapePoint(0f, 0f), ShapePoint(20f, 0f), ShapePoint(0f, 20f))
        )
        assertTrue(GeometryMath.containsFill(ShapePoint(5f, 5f), triangle))
        assertTrue(!GeometryMath.containsFill(ShapePoint(15f, 15f), triangle))
    }

    @Test
    fun `rotated rectangles use rotated bounds and hit testing`() {
        val rectangle = shape(
            GeometryKind.RECTANGLE,
            listOf(ShapePoint(0f, 0f), ShapePoint(100f, 50f))
        ).copy(rotationDegrees = 90f)

        val bounds = GeometryMath.bounds(rectangle)
        assertEquals(50f, bounds.width, 0.001f)
        assertEquals(100f, bounds.height, 0.001f)
        assertTrue(GeometryMath.containsFill(ShapePoint(50f, 60f), rectangle))
        assertTrue(!GeometryMath.containsFill(ShapePoint(-10f, 25f), rectangle))
        assertEquals(90f, rectangle.rotationDegrees)

        val rotated = GeometryMath.rotated(rectangle, ShapePoint(50f, 25f), 30f)
        assertEquals(120f, rotated.rotationDegrees)
        assertEquals(4, GeometryMath.vertices(rectangle).size)
    }

    @Test
    fun `rotating point based shapes changes their stored points`() {
        val line = shape(
            GeometryKind.LINE,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))
        )
        val rotatedLine = GeometryMath.rotated(line, ShapePoint(0f, 0f), 90f)
        assertEquals(0f, rotatedLine.points[1].x, 0.001f)
        assertEquals(10f, rotatedLine.points[1].y, 0.001f)
        assertEquals(0f, rotatedLine.rotationDegrees)

        val polygon = shape(
            GeometryKind.POLYGON,
            listOf(
                ShapePoint(0f, 0f),
                ShapePoint(10f, 0f),
                ShapePoint(0f, 10f)
            )
        )
        val rotatedPolygon = GeometryMath.rotated(polygon, ShapePoint(0f, 0f), 90f)
        assertEquals(0f, rotatedPolygon.points[1].x, 0.001f)
        assertEquals(10f, rotatedPolygon.points[1].y, 0.001f)
    }

    @Test
    fun `intersections angles and arc sweeps are computed`() {
        val first = GeometrySegment(ShapePoint(0f, 0f), ShapePoint(10f, 10f))
        val second = GeometrySegment(ShapePoint(0f, 10f), ShapePoint(10f, 0f))
        val intersection = GeometryMath.intersectSegments(first, second)
        assertNotNull(intersection)
        assertEquals(5f, intersection.x, 0.001f)
        assertEquals(5f, intersection.y, 0.001f)
        assertNull(
            GeometryMath.intersectSegments(
                first,
                GeometrySegment(ShapePoint(20f, 20f), ShapePoint(30f, 30f))
            )
        )

        assertEquals(
            90f,
            GeometryMath.angleDegrees(
                ShapePoint(0f, 0f),
                ShapePoint(5f, 0f),
                ShapePoint(0f, 5f)
            ),
            0.001f
        )
        assertEquals(0f, GeometryMath.segmentAngleDegrees(ShapePoint(0f, 0f), ShapePoint(5f, 0f)))
        assertEquals(
            90f,
            GeometryMath.arcSweepDegrees(
                listOf(ShapePoint(0f, 0f), ShapePoint(5f, 0f), ShapePoint(0f, 5f))
            ),
            0.001f
        )
    }

    @Test
    fun `translation scaling and rotation preserve valid geometry`() {
        val triangle = shape(
            GeometryKind.POLYGON,
            listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f), ShapePoint(0f, 10f))
        )

        val translated = GeometryMath.translated(triangle, 5f, 5f)
        assertEquals(5f, translated.points[0].x)
        assertEquals(5f, translated.points[0].y)

        val scaled = GeometryMath.scaled(triangle, ShapePoint(0f, 0f), 2f)
        assertEquals(20f, scaled.points[1].x)
        assertEquals(20f, scaled.points[2].y)

        val rotated = GeometryMath.rotated(triangle, ShapePoint(0f, 0f), 90f)
        assertEquals(0f, rotated.points[1].x, 0.001f)
        assertEquals(10f, rotated.points[1].y, 0.001f)
        shouldThrow<IllegalArgumentException> {
            GeometryMath.scaled(triangle, ShapePoint(0f, 0f), 0f)
        }
    }
}
