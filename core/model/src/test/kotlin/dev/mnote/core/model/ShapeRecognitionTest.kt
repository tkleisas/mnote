package dev.mnote.core.model

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class ShapeRecognitionTest {
    @Test
    fun `recognizes a straight stroke as a line and snaps horizontal`() {
        val points = (0..20).map { index ->
            ShapePoint(index * 5f, 2f + (index % 2) * 0.4f)
        }

        val recognized = ShapeRecognition.recognize(points)

        assertNotNull(recognized)
        assertEquals(GeometryKind.LINE, recognized.kind)
        assertEquals(recognized.points[0].y, recognized.points[1].y)
    }

    @Test
    fun `recognizes a closed rectangle outline`() {
        val points = rectanglePoints(100f, 60f)

        val recognized = ShapeRecognition.recognize(points)

        assertNotNull(recognized)
        assertEquals(GeometryKind.RECTANGLE, recognized.kind)
        val first = recognized.points.first()
        val second = recognized.points.last()
        assertEquals(0f, minOf(first.x, second.x))
        assertEquals(100f, maxOf(first.x, second.x))
        assertEquals(0f, minOf(first.y, second.y))
        assertEquals(60f, maxOf(first.y, second.y))
    }

    @Test
    fun `recognizes an ellipse outline`() {
        val points = (0 until 64).map { index ->
            val angle = 2.0 * Math.PI * index / 64
            ShapePoint(
                x = 60f + 50f * cos(angle).toFloat(),
                y = 40f + 25f * sin(angle).toFloat()
            )
        } + ShapePoint(110f, 40f)

        val recognized = ShapeRecognition.recognize(points)

        assertNotNull(recognized)
        assertEquals(GeometryKind.ELLIPSE, recognized.kind)
    }

    @Test
    fun `does not force a shape from a scribble`() {
        val points = listOf(
            ShapePoint(0f, 0f),
            ShapePoint(20f, 30f),
            ShapePoint(40f, 5f),
            ShapePoint(60f, 50f),
            ShapePoint(30f, 70f),
            ShapePoint(0f, 40f)
        )

        assertNull(ShapeRecognition.recognize(points))
    }

    @Test
    fun `requires enough points and path length`() {
        assertNull(
            ShapeRecognition.recognize(
                listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f))
            )
        )
        assertNull(
            ShapeRecognition.recognize(
                (0..5).map { ShapePoint(it * 0.5f, 0f) }
            )
        )
    }

    private fun rectanglePoints(width: Float, height: Float): List<ShapePoint> {
        val points = mutableListOf<ShapePoint>()
        for (index in 0..10) points += ShapePoint(width * index / 10f, 0f)
        for (index in 1..6) points += ShapePoint(width, height * index / 6f)
        for (index in 9 downTo 0) points += ShapePoint(width * index / 10f, height)
        for (index in 5 downTo 1) points += ShapePoint(0f, height * index / 6f)
        points += ShapePoint(0f, 0f)
        return points
    }
}
