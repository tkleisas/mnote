@file:Suppress("MagicNumber")

package dev.mnote.core.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class ShapeBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun contains(point: ShapePoint, margin: Float = 0f): Boolean =
        point.x >= left - margin && point.x <= right + margin &&
            point.y >= top - margin && point.y <= bottom + margin
}

data class GeometrySegment(val start: ShapePoint, val end: ShapePoint)

@Suppress("TooManyFunctions")
object GeometryMath {
    private const val ELLIPSE_SAMPLES = 64
    private const val ARC_SAMPLES = 48
    private const val LABEL_CHAR_WIDTH_PT = 6.5f
    private const val LABEL_HEIGHT_PT = 18f
    private const val LABEL_PADDING_PT = 4f
    private const val POINT_RADIUS_PT = 3f

    fun distance(first: ShapePoint, second: ShapePoint): Float = hypot(first.x - second.x, first.y - second.y)

    fun bounds(shape: GeometryShape): ShapeBounds = bounds(shape.kind, shape.points, shape.text, shape.rotationDegrees)

    fun bounds(
        kind: GeometryKind,
        points: List<ShapePoint>,
        text: String? = null,
        rotationDegrees: Float = 0f
    ): ShapeBounds {
        val base = when (kind) {
            GeometryKind.LABEL -> labelBounds(points[0], text)

            GeometryKind.POINT -> ShapeBounds(
                points[0].x - POINT_RADIUS_PT,
                points[0].y - POINT_RADIUS_PT,
                points[0].x + POINT_RADIUS_PT,
                points[0].y + POINT_RADIUS_PT
            )

            GeometryKind.CIRCLE,
            GeometryKind.ARC -> {
                val center = points[0]
                val radius = distance(center, points[1])
                ShapeBounds(
                    center.x - radius,
                    center.y - radius,
                    center.x + radius,
                    center.y + radius
                )
            }

            else -> ShapeBounds(
                left = points.minOf { it.x },
                top = points.minOf { it.y },
                right = points.maxOf { it.x },
                bottom = points.maxOf { it.y }
            )
        }
        return if (rotationDegrees != 0f && kind in RotatableBoxKinds) {
            rotatedBounds(base, rotationDegrees)
        } else {
            base
        }
    }

    fun vertices(shape: GeometryShape): List<ShapePoint> = when {
        shape.kind == GeometryKind.RECTANGLE && shape.rotationDegrees != 0f ->
            rotatePoints(rectangleCorners(shape.points), center(shape), shape.rotationDegrees)

        else -> shape.points
    }

    fun segments(shape: GeometryShape): List<GeometrySegment> = when (shape.kind) {
        GeometryKind.LINE,
        GeometryKind.ARROW -> listOf(GeometrySegment(shape.points[0], shape.points[1]))

        GeometryKind.RECTANGLE -> {
            val corners = if (shape.rotationDegrees != 0f) {
                rotatePoints(
                    rectangleCorners(shape.points),
                    center(shape),
                    shape.rotationDegrees
                )
            } else {
                rectangleCorners(shape.points)
            }
            listOf(
                GeometrySegment(corners[0], corners[1]),
                GeometrySegment(corners[1], corners[2]),
                GeometrySegment(corners[2], corners[3]),
                GeometrySegment(corners[3], corners[0])
            )
        }

        GeometryKind.POLYGON -> shape.points.indices.map { index ->
            GeometrySegment(
                shape.points[index],
                shape.points[(index + 1) % shape.points.size]
            )
        }

        GeometryKind.ANGLE -> listOf(
            GeometrySegment(shape.points[1], shape.points[0]),
            GeometrySegment(shape.points[1], shape.points[2])
        )

        GeometryKind.ELLIPSE,
        GeometryKind.CIRCLE,
        GeometryKind.ARC,
        GeometryKind.POINT,
        GeometryKind.LABEL -> emptyList()
    }

    fun rectangleCorners(points: List<ShapePoint>): List<ShapePoint> {
        val left = min(points[0].x, points[1].x)
        val top = min(points[0].y, points[1].y)
        val right = max(points[0].x, points[1].x)
        val bottom = max(points[0].y, points[1].y)
        return listOf(
            ShapePoint(left, top),
            ShapePoint(right, top),
            ShapePoint(right, bottom),
            ShapePoint(left, bottom)
        )
    }

    fun containsFill(point: ShapePoint, shape: GeometryShape): Boolean =
        containsFill(point, shape.kind, shape.points, shape.rotationDegrees)

    fun containsFill(
        point: ShapePoint,
        kind: GeometryKind,
        points: List<ShapePoint>,
        rotationDegrees: Float = 0f
    ): Boolean {
        val localPoint = localPoint(point, kind, points, rotationDegrees)
        return when (kind) {
            GeometryKind.RECTANGLE -> bounds(kind, points).contains(localPoint)

            GeometryKind.CIRCLE -> distance(localPoint, points[0]) <=
                distance(points[0], points[1])

            GeometryKind.ELLIPSE -> {
                val bounds = bounds(kind, points)
                val radiusX = bounds.width / 2f
                val radiusY = bounds.height / 2f
                if (radiusX <= 0f || radiusY <= 0f) {
                    false
                } else {
                    val dx = (localPoint.x - bounds.centerX) / radiusX
                    val dy = (localPoint.y - bounds.centerY) / radiusY
                    dx * dx + dy * dy <= 1f
                }
            }

            GeometryKind.POLYGON -> polygonContains(localPoint, points)

            else -> false
        }
    }

    fun distanceTo(point: ShapePoint, shape: GeometryShape): Float =
        distanceTo(point, shape.kind, shape.points, shape.text, shape.rotationDegrees)

    fun distanceTo(
        point: ShapePoint,
        kind: GeometryKind,
        points: List<ShapePoint>,
        text: String? = null,
        rotationDegrees: Float = 0f
    ): Float {
        val localPoint = localPoint(point, kind, points, rotationDegrees)
        return when (kind) {
            GeometryKind.LINE,
            GeometryKind.ARROW,
            GeometryKind.RECTANGLE,
            GeometryKind.POLYGON,
            GeometryKind.ANGLE -> segmentsFor(kind, points)
                .minOfOrNull { segmentDistance(localPoint, it) }
                ?: Float.MAX_VALUE

            GeometryKind.ELLIPSE -> ellipseDistance(localPoint, points)

            GeometryKind.CIRCLE -> abs(
                distance(localPoint, points[0]) - distance(points[0], points[1])
            )

            GeometryKind.ARC -> arcDistance(localPoint, points)

            GeometryKind.POINT -> distance(localPoint, points[0])

            GeometryKind.LABEL -> if (bounds(kind, points, text).contains(point)) {
                0f
            } else {
                bounds(kind, points, text).let { b ->
                    minOf(
                        abs(point.x - b.left),
                        abs(point.x - b.right),
                        abs(point.y - b.top),
                        abs(point.y - b.bottom)
                    )
                }
            }
        }
    }

    fun segmentDistance(point: ShapePoint, segment: GeometrySegment): Float {
        val dx = segment.end.x - segment.start.x
        val dy = segment.end.y - segment.start.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) return distance(point, segment.start)
        var t = ((point.x - segment.start.x) * dx + (point.y - segment.start.y) * dy) /
            lengthSquared
        t = t.coerceIn(0f, 1f)
        return distance(point, ShapePoint(segment.start.x + t * dx, segment.start.y + t * dy))
    }

    fun intersectSegments(first: GeometrySegment, second: GeometrySegment): ShapePoint? {
        val x1 = first.start.x
        val y1 = first.start.y
        val x2 = first.end.x
        val y2 = first.end.y
        val x3 = second.start.x
        val y3 = second.start.y
        val x4 = second.end.x
        val y4 = second.end.y
        val denominator = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        return if (denominator == 0f) {
            null
        } else {
            val t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / denominator
            val u = -((x1 - x2) * (y1 - y3) - (y1 - y2) * (x1 - x3)) / denominator
            if (t !in 0f..1f || u !in 0f..1f) {
                null
            } else {
                ShapePoint(x1 + t * (x2 - x1), y1 + t * (y2 - y1))
            }
        }
    }

    fun angleDegrees(vertex: ShapePoint, first: ShapePoint, second: ShapePoint): Float {
        val firstAngle = atan2(first.y - vertex.y, first.x - vertex.x)
        val secondAngle = atan2(second.y - vertex.y, second.x - vertex.x)
        var difference = Math.toDegrees((firstAngle - secondAngle).toDouble()).toFloat()
        difference = abs(difference) % 360f
        return if (difference > 180f) 360f - difference else difference
    }

    fun segmentAngleDegrees(start: ShapePoint, end: ShapePoint): Float {
        var degrees = Math.toDegrees(
            atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
        ).toFloat()
        degrees %= 360f
        if (degrees < 0f) degrees += 360f
        return degrees
    }

    fun arcStartDegrees(points: List<ShapePoint>): Float = segmentAngleDegrees(points[0], points[1])

    fun arcSweepDegrees(points: List<ShapePoint>): Float {
        val start = arcStartDegrees(points)
        val end = segmentAngleDegrees(points[0], points[2])
        var sweep = end - start
        if (sweep < 0f) sweep += 360f
        return sweep
    }

    fun translated(shape: GeometryShape, dx: Float, dy: Float): GeometryShape =
        shape.copy(points = shape.points.map { ShapePoint(it.x + dx, it.y + dy) })

    fun scaled(shape: GeometryShape, pivot: ShapePoint, factor: Float): GeometryShape {
        require(factor.isFinite() && factor > 0f) { "Scale factor must be positive" }
        return shape.copy(
            points = shape.points.map {
                ShapePoint(
                    pivot.x + (it.x - pivot.x) * factor,
                    pivot.y + (it.y - pivot.y) * factor
                )
            }
        )
    }

    fun rotated(shape: GeometryShape, pivot: ShapePoint, degrees: Float): GeometryShape = when {
        shape.kind == GeometryKind.POINT || shape.kind == GeometryKind.LABEL -> shape

        shape.kind in RotatableBoxKinds -> shape.copy(
            rotationDegrees = normalizeDegrees(shape.rotationDegrees + degrees)
        )

        else -> shape.copy(points = rotatePoints(shape.points, pivot, degrees))
    }

    fun center(shape: GeometryShape): ShapePoint {
        val bounds = bounds(shape.kind, shape.points, shape.text)
        return ShapePoint(bounds.centerX, bounds.centerY)
    }

    private fun localPoint(
        point: ShapePoint,
        kind: GeometryKind,
        points: List<ShapePoint>,
        rotationDegrees: Float
    ): ShapePoint {
        if (rotationDegrees == 0f || kind !in RotatableBoxKinds) return point
        val bounds = bounds(kind, points)
        return rotatePoint(
            point,
            ShapePoint(bounds.centerX, bounds.centerY),
            -rotationDegrees
        )
    }

    private fun rotatedBounds(bounds: ShapeBounds, degrees: Float): ShapeBounds {
        val center = ShapePoint(bounds.centerX, bounds.centerY)
        val corners = rotatePoints(
            listOf(
                ShapePoint(bounds.left, bounds.top),
                ShapePoint(bounds.right, bounds.top),
                ShapePoint(bounds.right, bounds.bottom),
                ShapePoint(bounds.left, bounds.bottom)
            ),
            center,
            degrees
        )
        return ShapeBounds(
            left = corners.minOf { it.x },
            top = corners.minOf { it.y },
            right = corners.maxOf { it.x },
            bottom = corners.maxOf { it.y }
        )
    }

    private fun rotatePoints(points: List<ShapePoint>, pivot: ShapePoint, degrees: Float): List<ShapePoint> =
        points.map { rotatePoint(it, pivot, degrees) }

    private fun rotatePoint(point: ShapePoint, pivot: ShapePoint, degrees: Float): ShapePoint {
        val radians = Math.toRadians(degrees.toDouble())
        val cosValue = cos(radians).toFloat()
        val sinValue = sin(radians).toFloat()
        val dx = point.x - pivot.x
        val dy = point.y - pivot.y
        return ShapePoint(
            pivot.x + dx * cosValue - dy * sinValue,
            pivot.y + dx * sinValue + dy * cosValue
        )
    }

    private fun normalizeDegrees(degrees: Float): Float {
        var normalized = degrees % 360f
        if (normalized < 0f) normalized += 360f
        return normalized
    }

    private val RotatableBoxKinds = setOf(GeometryKind.RECTANGLE, GeometryKind.ELLIPSE)

    private fun segmentsFor(kind: GeometryKind, points: List<ShapePoint>): List<GeometrySegment> = when (kind) {
        GeometryKind.LINE,
        GeometryKind.ARROW -> listOf(GeometrySegment(points[0], points[1]))

        GeometryKind.RECTANGLE -> rectangleCorners(points).let { corners ->
            listOf(
                GeometrySegment(corners[0], corners[1]),
                GeometrySegment(corners[1], corners[2]),
                GeometrySegment(corners[2], corners[3]),
                GeometrySegment(corners[3], corners[0])
            )
        }

        GeometryKind.POLYGON -> points.indices.map { index ->
            GeometrySegment(points[index], points[(index + 1) % points.size])
        }

        GeometryKind.ANGLE -> listOf(
            GeometrySegment(points[1], points[0]),
            GeometrySegment(points[1], points[2])
        )

        GeometryKind.ELLIPSE,
        GeometryKind.CIRCLE,
        GeometryKind.ARC,
        GeometryKind.POINT,
        GeometryKind.LABEL -> emptyList()
    }

    private fun ellipseDistance(point: ShapePoint, points: List<ShapePoint>): Float {
        val bounds = bounds(GeometryKind.ELLIPSE, points)
        val radiusX = bounds.width / 2f
        val radiusY = bounds.height / 2f
        if (radiusX <= 0f || radiusY <= 0f) return Float.MAX_VALUE
        var closest = Float.MAX_VALUE
        repeat(ELLIPSE_SAMPLES) { index ->
            val angle = 2.0 * Math.PI * index / ELLIPSE_SAMPLES
            val sample = ShapePoint(
                bounds.centerX + radiusX * cos(angle).toFloat(),
                bounds.centerY + radiusY * sin(angle).toFloat()
            )
            closest = min(closest, distance(point, sample))
        }
        return closest
    }

    private fun arcDistance(point: ShapePoint, points: List<ShapePoint>): Float {
        val center = points[0]
        val radius = distance(center, points[1])
        if (radius <= 0f) return Float.MAX_VALUE
        val startRadians = Math.toRadians(arcStartDegrees(points).toDouble())
        val sweepRadians = Math.toRadians(arcSweepDegrees(points).toDouble())
        var closest = Float.MAX_VALUE
        repeat(ARC_SAMPLES) { index ->
            val angle = startRadians + sweepRadians * index / ARC_SAMPLES
            val sample = ShapePoint(
                center.x + radius * cos(angle).toFloat(),
                center.y + radius * sin(angle).toFloat()
            )
            closest = min(closest, distance(point, sample))
        }
        return closest
    }

    private fun polygonContains(point: ShapePoint, points: List<ShapePoint>): Boolean {
        var inside = false
        var previous = points.last()
        points.forEach { current ->
            if (
                (current.y > point.y) != (previous.y > point.y) &&
                point.x < (previous.x - current.x) * (point.y - current.y) /
                (previous.y - current.y) + current.x
            ) {
                inside = !inside
            }
            previous = current
        }
        return inside
    }

    private fun labelBounds(anchor: ShapePoint, text: String?): ShapeBounds {
        val width = max((text?.length ?: 0) * LABEL_CHAR_WIDTH_PT, 10f) +
            LABEL_PADDING_PT * 2f
        val halfWidth = width / 2f
        val halfHeight = LABEL_HEIGHT_PT / 2f
        return ShapeBounds(
            anchor.x - halfWidth,
            anchor.y - halfHeight,
            anchor.x + halfWidth,
            anchor.y + halfHeight
        )
    }
}
