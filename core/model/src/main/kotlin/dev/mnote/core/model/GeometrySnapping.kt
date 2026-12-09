@file:Suppress("MagicNumber")

package dev.mnote.core.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

const val MM_TO_PAGE_PT: Float = 72f / 25.4f
const val MM_PER_PAGE_PT: Float = 25.4f / 72f

data class GeometrySnapOptions(
    val snapToGrid: Boolean = true,
    val snapToPoints: Boolean = true,
    val snapToIntersections: Boolean = true,
    val snapToAngles: Boolean = true,
    val gridStepPt: Float = 5f * MM_TO_PAGE_PT,
    val pointTolerancePt: Float = 10f,
    val angleToleranceDegrees: Float = 5f,
    val angleStepDegrees: Float = 15f
)

@Suppress("TooManyFunctions")
object GeometrySnapping {
    fun candidatePoints(
        shapes: List<GeometryShape>,
        options: GeometrySnapOptions = GeometrySnapOptions()
    ): List<ShapePoint> {
        val vertices = if (options.snapToPoints) {
            shapes.flatMap(GeometryMath::vertices)
        } else {
            emptyList()
        }
        val intersections = if (
            options.snapToIntersections && shapes.size >= 2
        ) {
            intersectionPoints(shapes)
        } else {
            emptyList()
        }
        return (vertices + intersections).distinct()
    }

    fun intersectionPoints(shapes: List<GeometryShape>): List<ShapePoint> {
        val segments = shapes.flatMap(GeometryMath::segments)
        val result = mutableListOf<ShapePoint>()
        for (firstIndex in segments.indices) {
            for (secondIndex in firstIndex + 1 until segments.size) {
                val point = GeometryMath.intersectSegments(
                    segments[firstIndex],
                    segments[secondIndex]
                ) ?: continue
                if (result.none { GeometryMath.distance(it, point) < 0.5f }) {
                    result += point
                }
            }
        }
        return result
    }

    fun snapPoint(raw: ShapePoint, candidates: List<ShapePoint>, options: GeometrySnapOptions): ShapePoint {
        nearest(raw, candidates, options.pointTolerancePt)?.let { return it }
        return if (options.snapToGrid) snapToGrid(raw, options.gridStepPt) else raw
    }

    fun snapSegmentEnd(
        start: ShapePoint,
        raw: ShapePoint,
        candidates: List<ShapePoint>,
        options: GeometrySnapOptions
    ): ShapePoint {
        val point = nearest(raw, candidates, options.pointTolerancePt)
            ?: if (options.snapToAngles) snapToAngle(start, raw, options) else null
        return point ?: if (options.snapToGrid) snapToGrid(raw, options.gridStepPt) else raw
    }

    fun snapToAngle(vertex: ShapePoint, raw: ShapePoint, options: GeometrySnapOptions): ShapePoint? {
        val length = GeometryMath.distance(vertex, raw)
        return if (length <= 0f) {
            null
        } else {
            val angle = GeometryMath.segmentAngleDegrees(vertex, raw)
            val snapped = (angle / options.angleStepDegrees).roundToInt() *
                options.angleStepDegrees
            if (angularDistance(angle, snapped) > options.angleToleranceDegrees) {
                null
            } else {
                val radians = Math.toRadians(snapped.toDouble())
                ShapePoint(
                    vertex.x + length * cos(radians).toFloat(),
                    vertex.y + length * sin(radians).toFloat()
                )
            }
        }
    }

    fun snapAngleFromReference(
        vertex: ShapePoint,
        reference: ShapePoint,
        raw: ShapePoint,
        options: GeometrySnapOptions
    ): ShapePoint? {
        val length = GeometryMath.distance(vertex, raw)
        return if (length <= 0f) {
            null
        } else {
            val referenceAngle = GeometryMath.segmentAngleDegrees(vertex, reference)
            val rawAngle = GeometryMath.segmentAngleDegrees(vertex, raw)
            val delta = signedAngleDelta(rawAngle, referenceAngle)
            val snappedDelta = (delta / options.angleStepDegrees).roundToInt() *
                options.angleStepDegrees
            if (angularDistance(delta, snappedDelta) > options.angleToleranceDegrees) {
                null
            } else {
                val radians = Math.toRadians((referenceAngle + snappedDelta).toDouble())
                ShapePoint(
                    vertex.x + length * cos(radians).toFloat(),
                    vertex.y + length * sin(radians).toFloat()
                )
            }
        }
    }

    fun snapArcEnd(center: ShapePoint, start: ShapePoint, raw: ShapePoint, options: GeometrySnapOptions): ShapePoint {
        val radius = GeometryMath.distance(center, start)
        val startAngle = GeometryMath.segmentAngleDegrees(center, start)
        val rawAngle = GeometryMath.segmentAngleDegrees(center, raw)
        val delta = signedAngleDelta(rawAngle, startAngle)
        val stepDelta = (delta / options.angleStepDegrees).roundToInt() *
            options.angleStepDegrees
        val snappedDelta = if (
            options.snapToAngles &&
            angularDistance(delta, stepDelta) <= options.angleToleranceDegrees
        ) {
            stepDelta
        } else {
            delta
        }
        val radians = Math.toRadians((startAngle + snappedDelta).toDouble())
        return ShapePoint(
            center.x + radius * cos(radians).toFloat(),
            center.y + radius * sin(radians).toFloat()
        )
    }

    private fun signedAngleDelta(raw: Float, reference: Float): Float {
        var delta = raw - reference
        while (delta > 180f) delta -= 360f
        while (delta < -180f) delta += 360f
        return delta
    }

    fun snapToGrid(point: ShapePoint, step: Float): ShapePoint {
        if (step <= 0f) return point
        return ShapePoint(
            (point.x / step).roundToInt() * step,
            (point.y / step).roundToInt() * step
        )
    }

    fun angularDistance(first: Float, second: Float): Float {
        val difference = abs(first - second) % 360f
        return if (difference > 180f) 360f - difference else difference
    }

    private fun nearest(point: ShapePoint, candidates: List<ShapePoint>, tolerance: Float): ShapePoint? = candidates
        .asSequence()
        .map { it to GeometryMath.distance(it, point) }
        .filter { it.second <= tolerance }
        .minByOrNull { it.second }
        ?.first
}
