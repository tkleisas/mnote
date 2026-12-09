@file:Suppress("MagicNumber", "ReturnCount")

package dev.mnote.core.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class RecognizedShape(val kind: GeometryKind, val points: List<ShapePoint>)

/**
 * Conservative single-stroke recognition for the common geometry primitives.
 * It returns null rather than forcing a doubtful interpretation.
 */
object ShapeRecognition {
    private const val MIN_POINTS = 5
    private const val MIN_PATH_LENGTH_PT = 20f
    private const val LINE_STRAIGHTNESS = 0.07f
    private const val LINE_PATH_RATIO = 1.18f
    private const val CLOSED_FRACTION = 0.14f
    private const val ELLIPSE_MEAN_ERROR = 0.16f
    private const val ELLIPSE_MAX_ERROR = 0.38f
    private const val RECT_EDGE_FRACTION = 0.1f
    private const val RECT_PERIMETER_MIN = 0.7f
    private const val RECT_PERIMETER_MAX = 1.4f

    fun recognize(points: List<ShapePoint>): RecognizedShape? {
        val cleaned = cleanup(points)
        if (cleaned.size < MIN_POINTS) return null
        val length = pathLength(cleaned)
        if (length < MIN_PATH_LENGTH_PT) return null
        val bounds = bounds(cleaned)
        val diagonal = hypot(bounds.width.toDouble(), bounds.height.toDouble()).toFloat()
        if (diagonal <= 1f) return null
        val closed = GeometryMath.distance(cleaned.first(), cleaned.last()) <=
            max(6f, diagonal * CLOSED_FRACTION)

        if (!closed) {
            line(cleaned, length)?.let { return it }
        }

        if (closed) {
            ellipse(cleaned, bounds)?.let { return it }
            rectangle(cleaned, bounds, diagonal, length)?.let { return it }
        }

        return null
    }

    private fun line(points: List<ShapePoint>, length: Float): RecognizedShape? {
        val start = points.first()
        val end = points.last()
        val chord = GeometryMath.distance(start, end)
        if (chord < MIN_PATH_LENGTH_PT || length / chord > LINE_PATH_RATIO) return null
        val maxDeviation = points.maxOf { point ->
            GeometryMath.segmentDistance(point, GeometrySegment(start, end))
        }
        if (maxDeviation / chord > LINE_STRAIGHTNESS) return null
        val angle = GeometryMath.segmentAngleDegrees(start, end)
        val horizontal = angle <= 3f || angle >= 357f || abs(angle - 180f) <= 3f
        val vertical = abs(angle - 90f) <= 3f || abs(angle - 270f) <= 3f
        val snappedEnd = when {
            horizontal -> ShapePoint(end.x, start.y)
            vertical -> ShapePoint(start.x, end.y)
            else -> end
        }
        return RecognizedShape(GeometryKind.LINE, listOf(start, snappedEnd))
    }

    private fun rectangle(
        points: List<ShapePoint>,
        bounds: ShapeBounds,
        diagonal: Float,
        length: Float
    ): RecognizedShape? {
        if (bounds.width <= 1f || bounds.height <= 1f) return null
        val perimeter = 2f * (bounds.width + bounds.height)
        val ratio = length / perimeter
        if (ratio !in RECT_PERIMETER_MIN..RECT_PERIMETER_MAX) return null
        val corners = GeometryMath.rectangleCorners(
            listOf(
                ShapePoint(bounds.left, bounds.top),
                ShapePoint(bounds.right, bounds.bottom)
            )
        )
        val maximumEdgeDistance = points.maxOf { point ->
            corners.indices.minOf { index ->
                GeometryMath.segmentDistance(
                    point,
                    GeometrySegment(corners[index], corners[(index + 1) % corners.size])
                )
            }
        }
        if (maximumEdgeDistance / diagonal > RECT_EDGE_FRACTION) return null
        return RecognizedShape(
            GeometryKind.RECTANGLE,
            listOf(
                ShapePoint(bounds.left, bounds.top),
                ShapePoint(bounds.right, bounds.bottom)
            )
        )
    }

    private fun ellipse(points: List<ShapePoint>, bounds: ShapeBounds): RecognizedShape? {
        val radiusX = bounds.width / 2f
        val radiusY = bounds.height / 2f
        if (radiusX <= 1f || radiusY <= 1f) return null
        val errors = points.map { point ->
            val dx = (point.x - bounds.centerX) / radiusX
            val dy = (point.y - bounds.centerY) / radiusY
            abs(sqrt(dx * dx + dy * dy) - 1f)
        }
        if (errors.average() > ELLIPSE_MEAN_ERROR) return null
        if (errors.max() > ELLIPSE_MAX_ERROR) return null
        return RecognizedShape(
            GeometryKind.ELLIPSE,
            listOf(
                ShapePoint(bounds.left, bounds.top),
                ShapePoint(bounds.right, bounds.bottom)
            )
        )
    }

    private fun cleanup(points: List<ShapePoint>): List<ShapePoint> {
        val result = mutableListOf<ShapePoint>()
        points.forEach { point ->
            val previous = result.lastOrNull()
            if (previous == null || GeometryMath.distance(previous, point) >= 0.5f) {
                result += point
            }
        }
        return result
    }

    private fun pathLength(points: List<ShapePoint>): Float {
        var length = 0f
        for (index in 1 until points.size) {
            length += GeometryMath.distance(points[index - 1], points[index])
        }
        return length
    }

    private fun bounds(points: List<ShapePoint>): ShapeBounds {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        points.forEach { point ->
            left = min(left, point.x)
            top = min(top, point.y)
            right = max(right, point.x)
            bottom = max(bottom, point.y)
        }
        return ShapeBounds(left, top, right, bottom)
    }
}
