package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.PageObjectPlacement
import dev.mnote.core.model.Point

internal data class PageBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun contains(point: Point): Boolean = point.x in left..right && point.y in top..bottom

    fun union(other: PageBounds): PageBounds = PageBounds(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom)
    )
}

internal fun PageObjectPlacement.selectionPoints(): List<Point> {
    val points = corners().map { Point(it.x, it.y) }
    return points + Point(centerX, centerY)
}

internal object LassoGeometry {
    private const val MIN_POLYGON_POINTS = 3

    fun contains(polygon: List<Point>, point: Point): Boolean {
        if (polygon.size < MIN_POLYGON_POINTS) return false
        var inside = false
        var previous = polygon.last()
        for (current in polygon) {
            val crosses = (current.y > point.y) != (previous.y > point.y)
            if (crosses) {
                val x = (previous.x - current.x) * (point.y - current.y) /
                    (previous.y - current.y) + current.x
                if (point.x < x) inside = !inside
            }
            previous = current
        }
        return inside
    }

    fun polylineSelected(points: List<Point>, polygon: List<Point>): Boolean = points.any { contains(polygon, it) }

    fun bounds(points: List<Point>): PageBounds? {
        if (points.isEmpty()) return null
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        points.forEach { point ->
            left = minOf(left, point.x)
            top = minOf(top, point.y)
            right = maxOf(right, point.x)
            bottom = maxOf(bottom, point.y)
        }
        return PageBounds(left, top, right, bottom)
    }
}
