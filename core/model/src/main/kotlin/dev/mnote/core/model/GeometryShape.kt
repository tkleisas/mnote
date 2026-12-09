@file:Suppress("MagicNumber")

package dev.mnote.core.model

import java.time.Instant

enum class GeometryKind {
    LINE,
    ARROW,
    RECTANGLE,
    ELLIPSE,
    CIRCLE,
    POLYGON,
    ARC,
    ANGLE,
    POINT,
    LABEL
}

data class ShapePoint(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && y.isFinite()) { "Shape point must be finite" }
    }
}

data class GeometryStyle(val strokeColorArgb: Int, val strokeWidthPt: Float, val fillColorArgb: Int? = null) {
    init {
        require(strokeWidthPt.isFinite() && strokeWidthPt > 0f) {
            "Geometry stroke width must be positive"
        }
    }
}

data class GeometryShape(
    val id: ItemId,
    val z: Int,
    val kind: GeometryKind,
    val points: List<ShapePoint>,
    val style: GeometryStyle,
    val text: String? = null,
    val createdAt: Instant,
    val rotationDegrees: Float = 0f
) {
    init {
        require(z >= 0) { "Geometry z-index must not be negative" }
        require(rotationDegrees.isFinite()) { "Geometry rotation must be finite" }
        validateGeometry(kind = kind, points = points, text = text)
    }
}

data class NewGeometryShape(
    val kind: GeometryKind,
    val points: List<ShapePoint>,
    val style: GeometryStyle,
    val text: String? = null,
    val rotationDegrees: Float = 0f
) {
    init {
        require(rotationDegrees.isFinite()) { "Geometry rotation must be finite" }
        validateGeometry(kind = kind, points = points, text = text)
    }
}

@Suppress("CyclomaticComplexMethod")
private fun validateGeometry(kind: GeometryKind, points: List<ShapePoint>, text: String?) {
    when (kind) {
        GeometryKind.LINE,
        GeometryKind.ARROW -> require(points.size == 2 && points[0] != points[1]) {
            "$kind requires two distinct points"
        }

        GeometryKind.RECTANGLE,
        GeometryKind.ELLIPSE -> requireBox(points, kind)

        GeometryKind.CIRCLE -> require(points.size == 2 && points[0] != points[1]) {
            "CIRCLE requires a center and an edge point"
        }

        GeometryKind.POLYGON -> require(points.size >= 3) {
            "POLYGON requires at least three points"
        }

        GeometryKind.ARC -> require(
            points.size == 3 && points[0] != points[1] &&
                points[0] != points[2] && points[1] != points[2]
        ) { "ARC requires a center, start point, and distinct end point" }

        GeometryKind.ANGLE -> require(
            points.size == 3 && points[1] != points[0] && points[1] != points[2]
        ) { "ANGLE requires two rays and a vertex" }

        GeometryKind.POINT -> require(points.size == 1) {
            "POINT requires one point"
        }

        GeometryKind.LABEL -> require(points.size == 1 && !text.isNullOrBlank()) {
            "LABEL requires one anchor point and non-blank text"
        }
    }
}

private fun requireBox(points: List<ShapePoint>, kind: GeometryKind) {
    require(points.size == 2) { "$kind requires two opposite corners" }
    val dx = points[0].x - points[1].x
    val dy = points[0].y - points[1].y
    require(dx != 0f && dy != 0f) { "$kind requires non-zero width and height" }
}
