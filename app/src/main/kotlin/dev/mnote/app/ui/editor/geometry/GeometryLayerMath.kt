@file:Suppress("MagicNumber", "TooManyFunctions")

package dev.mnote.app.ui.editor.geometry

import androidx.compose.ui.geometry.Offset
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Page
import dev.mnote.core.model.ShapePoint
import kotlin.math.max
import kotlin.math.min

private val FillableKinds = setOf(
    GeometryKind.RECTANGLE,
    GeometryKind.ELLIPSE,
    GeometryKind.CIRCLE,
    GeometryKind.POLYGON
)

internal const val MIN_DRAW_PT = 2.5f
internal const val MIN_POLYGON_VERTEX_PT = 4f
internal const val HIT_TOLERANCE_PX = 14f
internal const val HANDLE_RADIUS_PX = 11f
internal const val DELETE_RADIUS_PX = 13f
internal const val ROTATE_HANDLE_OFFSET_PX = 28f
internal const val VERTEX_RADIUS_PX = 12f
internal const val SELECTION_COLOR = 0xFF1565C0.toInt()

internal fun Offset.toPagePoint(pageScale: Float): ShapePoint = ShapePoint(x / pageScale, y / pageScale)

internal fun DrawingTool.toGeometryKind(): GeometryKind? = when (this) {
    DrawingTool.LINE -> GeometryKind.LINE
    DrawingTool.ARROW -> GeometryKind.ARROW
    DrawingTool.RECTANGLE -> GeometryKind.RECTANGLE
    DrawingTool.ELLIPSE -> GeometryKind.ELLIPSE
    DrawingTool.CIRCLE -> GeometryKind.CIRCLE
    DrawingTool.POLYGON -> GeometryKind.POLYGON
    DrawingTool.ARC -> GeometryKind.ARC
    DrawingTool.ANGLE -> GeometryKind.ANGLE
    DrawingTool.POINT -> GeometryKind.POINT
    DrawingTool.LABEL -> GeometryKind.LABEL
    else -> null
}

internal fun fillColor(kind: GeometryKind, fillShapes: Boolean, strokeColorArgb: Int): Int? =
    if (fillShapes && kind in FillableKinds) {
        (strokeColorArgb and 0x00FFFFFF) or 0x22000000
    } else {
        null
    }

internal fun clampToPage(point: ShapePoint, page: Page): ShapePoint = ShapePoint(
    point.x.coerceIn(0f, page.spec.widthPt),
    point.y.coerceIn(0f, page.spec.heightPt)
)

internal fun clampShapeToPage(shape: GeometryShape, page: Page): GeometryShape {
    val bounds = GeometryMath.bounds(shape)
    val dx = when {
        bounds.left < 0f -> -bounds.left
        bounds.right > page.spec.widthPt -> page.spec.widthPt - bounds.right
        else -> 0f
    }
    val dy = when {
        bounds.top < 0f -> -bounds.top
        bounds.bottom > page.spec.heightPt -> page.spec.heightPt - bounds.bottom
        else -> 0f
    }
    return if (dx == 0f && dy == 0f) shape else GeometryMath.translated(shape, dx, dy)
}

internal fun resizeShape(shape: GeometryShape, current: ShapePoint, page: Page): GeometryShape {
    val bounds = GeometryMath.bounds(shape)
    val factorX = if (bounds.width > 0f) {
        (current.x - bounds.left) / bounds.width
    } else {
        1f
    }
    val factorY = if (bounds.height > 0f) {
        (current.y - bounds.top) / bounds.height
    } else {
        1f
    }
    val maxFactorX = if (bounds.width > 0f) {
        (page.spec.widthPt - bounds.left) / bounds.width
    } else {
        Float.MAX_VALUE
    }
    val maxFactorY = if (bounds.height > 0f) {
        (page.spec.heightPt - bounds.top) / bounds.height
    } else {
        Float.MAX_VALUE
    }
    val factor = min(min(max(factorX, factorY), maxFactorX), maxFactorY)
        .coerceIn(0.05f, 20f)
    return GeometryMath.scaled(shape, ShapePoint(bounds.left, bounds.top), factor)
}

internal fun hitTestShape(page: Page, point: ShapePoint, pageScale: Float, selectedId: ItemId?): GeometryShape? {
    val outlineHit = page.shapes.asReversed().firstOrNull {
        GeometryMath.distanceTo(point, it) <= HIT_TOLERANCE_PX / pageScale
    }
    val fillHit = page.shapes.asReversed().firstOrNull {
        it.style.fillColorArgb != null && GeometryMath.containsFill(point, it)
    }
    return outlineHit ?: fillHit ?: page.shapes.firstOrNull {
        it.id == selectedId &&
            GeometryMath.bounds(it).contains(point, HIT_TOLERANCE_PX / pageScale)
    }
}

internal fun editableVertices(shape: GeometryShape): List<ShapePoint> {
    if (
        shape.kind == GeometryKind.RECTANGLE ||
        shape.kind == GeometryKind.ELLIPSE
    ) {
        if (shape.rotationDegrees != 0f) return emptyList()
    }
    return shape.points
}

internal fun vertexIndexAt(shape: GeometryShape, point: ShapePoint, pageScale: Float): Int =
    editableVertices(shape).indexOfFirst {
        GeometryMath.distance(it, point) <= VERTEX_RADIUS_PX / pageScale
    }
