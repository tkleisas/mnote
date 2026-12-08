package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.Point

internal fun isPointNearPolyline(points: List<Point>, target: Point, radius: Float): Boolean {
    if (points.isEmpty()) return false
    val radiusSquared = radius * radius
    return if (points.size == 1) {
        points[0].distanceSquaredTo(target) <= radiusSquared
    } else {
        (0 until points.lastIndex).any { index ->
            distanceToSegmentSquared(target, points[index], points[index + 1]) <= radiusSquared
        }
    }
}

private fun Point.distanceSquaredTo(other: Point): Float {
    val dx = x - other.x
    val dy = y - other.y
    return dx * dx + dy * dy
}

private fun distanceToSegmentSquared(point: Point, start: Point, end: Point): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0f) return point.distanceSquaredTo(start)

    val projection = (
        (point.x - start.x) * dx +
            (point.y - start.y) * dy
        ) / lengthSquared
    val t = projection.coerceIn(0f, 1f)
    return point.distanceSquaredTo(
        Point(x = start.x + t * dx, y = start.y + t * dy)
    )
}
