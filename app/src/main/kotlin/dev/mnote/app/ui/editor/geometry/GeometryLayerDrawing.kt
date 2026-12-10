@file:Suppress("MagicNumber", "LongMethod", "TooManyFunctions")

package dev.mnote.app.ui.editor.geometry

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.MM_TO_PAGE_PT
import dev.mnote.core.model.Page
import dev.mnote.core.model.ShapePoint

internal fun drawVertexHandles(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val vertices = editableVertices(shape)
    val radius = VERTEX_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.5f / pageScale
    }
    canvas.save()
    canvas.scale(pageScale, pageScale)
    vertices.forEach { vertex ->
        canvas.drawCircle(vertex.x, vertex.y, radius, fill)
        canvas.drawCircle(vertex.x, vertex.y, radius, outline)
    }
    drawRotationHandle(canvas, shape, pageScale, rotationDegrees)
    canvas.restore()
}

internal data class SelectionHandles(
    val delete: ShapePoint,
    val duplicate: ShapePoint,
    val rotate: ShapePoint,
    val resize: ShapePoint
)

internal fun selectionHandles(shape: GeometryShape, pageScale: Float): SelectionHandles {
    val bounds = GeometryMath.bounds(shape)
    val rotateOffset = ROTATE_HANDLE_OFFSET_PX / pageScale
    return SelectionHandles(
        delete = ShapePoint(bounds.right, bounds.top),
        duplicate = ShapePoint(bounds.left, bounds.top),
        rotate = ShapePoint(bounds.centerX, bounds.bottom + rotateOffset),
        resize = ShapePoint(bounds.right, bounds.bottom)
    )
}

internal fun isDeleteHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).delete, point) <=
        DELETE_RADIUS_PX / pageScale

internal fun isDuplicateHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).duplicate, point) <=
        HANDLE_RADIUS_PX / pageScale

internal fun isRotateHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).rotate, point) <=
        HANDLE_RADIUS_PX / pageScale

internal fun isResizeHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).resize, point) <=
        HANDLE_RADIUS_PX / pageScale

internal fun signedAngleDelta(current: Float, start: Float): Float {
    var delta = current - start
    while (delta > 180f) delta -= 360f
    while (delta < -180f) delta += 360f
    return delta
}

internal fun drawGuides(
    canvas: android.graphics.Canvas,
    page: Page,
    pageScale: Float,
    draftKind: GeometryKind?,
    draftPoints: List<ShapePoint>
) {
    canvas.save()
    canvas.scale(pageScale, pageScale)
    drawRuler(canvas, page, pageScale)
    if (draftKind == GeometryKind.ANGLE && draftPoints.isNotEmpty()) {
        drawProtractor(canvas, draftPoints[0], pageScale)
    }
    canvas.restore()
}

internal fun drawRuler(canvas: android.graphics.Canvas, page: Page, pageScale: Float) {
    val band = 20f / pageScale
    val bandPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(210, 255, 255, 255)
        style = android.graphics.Paint.Style.FILL
    }
    val tick = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        strokeWidth = 0.8f / pageScale
    }
    val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        textSize = 7f / pageScale
    }
    canvas.drawRect(0f, 0f, page.spec.widthPt, band, bandPaint)
    var millimetres = 0
    var x = 0f
    while (x <= page.spec.widthPt) {
        val length = when {
            millimetres % 10 == 0 -> 9f / pageScale
            millimetres % 5 == 0 -> 6f / pageScale
            else -> 3f / pageScale
        }
        canvas.drawLine(x, 0f, x, length, tick)
        if (millimetres % 10 == 0) {
            canvas.drawText(
                (millimetres / 10).toString(),
                x + 1f / pageScale,
                band - 2f / pageScale,
                text
            )
        }
        x += MM_TO_PAGE_PT
        millimetres++
    }
    var y = 0f
    while (y <= page.spec.heightPt) {
        canvas.drawLine(0f, y, 4f / pageScale, y, tick)
        y += MM_TO_PAGE_PT
    }
}

internal fun drawProtractor(canvas: android.graphics.Canvas, vertex: ShapePoint, pageScale: Float) {
    val radius = 46f / pageScale
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 0.8f / pageScale
    }
    canvas.drawCircle(vertex.x, vertex.y, radius, paint)
    var degrees = 0
    while (degrees < 360) {
        val radians = Math.toRadians(degrees.toDouble())
        val cosValue = kotlin.math.cos(radians).toFloat()
        val sinValue = kotlin.math.sin(radians).toFloat()
        val length = if (degrees % 45 == 0) 9f / pageScale else 5f / pageScale
        canvas.drawLine(
            vertex.x + (radius - length) * cosValue,
            vertex.y + (radius - length) * sinValue,
            vertex.x + radius * cosValue,
            vertex.y + radius * sinValue,
            paint
        )
        degrees += 15
    }
}

internal fun drawSelection(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val bounds = GeometryMath.bounds(shape)
    val margin = HANDLE_RADIUS_PX / pageScale
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.4f / pageScale
        pathEffect = android.graphics.DashPathEffect(
            floatArrayOf(6f / pageScale, 4f / pageScale),
            0f
        )
    }
    canvas.save()
    canvas.scale(pageScale, pageScale)
    canvas.drawRect(
        bounds.left - margin,
        bounds.top - margin,
        bounds.right + margin,
        bounds.bottom + margin,
        paint
    )
    val handles = selectionHandles(shape, pageScale)
    val handleRadius = HANDLE_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(paint).apply {
        pathEffect = null
    }
    val icon = android.graphics.Paint(outline).apply {
        strokeWidth = 1.6f / pageScale
    }
    val crossSize = 4f / pageScale

    canvas.drawCircle(handles.delete.x, handles.delete.y, DELETE_RADIUS_PX / pageScale, fill)
    canvas.drawCircle(handles.delete.x, handles.delete.y, DELETE_RADIUS_PX / pageScale, outline)
    canvas.drawLine(
        handles.delete.x - crossSize,
        handles.delete.y - crossSize,
        handles.delete.x + crossSize,
        handles.delete.y + crossSize,
        icon
    )
    canvas.drawLine(
        handles.delete.x - crossSize,
        handles.delete.y + crossSize,
        handles.delete.x + crossSize,
        handles.delete.y - crossSize,
        icon
    )

    val duplicateSize = 4f / pageScale
    canvas.drawCircle(handles.duplicate.x, handles.duplicate.y, handleRadius, fill)
    canvas.drawCircle(handles.duplicate.x, handles.duplicate.y, handleRadius, outline)
    canvas.drawRect(
        handles.duplicate.x - duplicateSize,
        handles.duplicate.y - duplicateSize,
        handles.duplicate.x,
        handles.duplicate.y,
        icon
    )
    canvas.drawRect(
        handles.duplicate.x,
        handles.duplicate.y,
        handles.duplicate.x + duplicateSize,
        handles.duplicate.y + duplicateSize,
        icon
    )

    canvas.drawCircle(handles.resize.x, handles.resize.y, handleRadius, fill)
    canvas.drawCircle(handles.resize.x, handles.resize.y, handleRadius, outline)
    drawRotationHandle(canvas, shape, pageScale, rotationDegrees)
    canvas.restore()
}

internal fun drawRotationHandle(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val handle = selectionHandles(shape, pageScale).rotate
    val radius = HANDLE_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.5f / pageScale
    }
    canvas.drawCircle(handle.x, handle.y, radius, fill)
    canvas.drawCircle(handle.x, handle.y, radius, outline)
    val arrowRadius = 4f / pageScale
    canvas.drawArc(
        android.graphics.RectF(
            handle.x - arrowRadius,
            handle.y - arrowRadius,
            handle.x + arrowRadius,
            handle.y + arrowRadius
        ),
        40f,
        270f,
        false,
        outline
    )
    if (rotationDegrees != 0f) {
        val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = SELECTION_COLOR
            textSize = 8f / pageScale
            textAlign = android.graphics.Paint.Align.CENTER
        }
        canvas.drawText(
            String.format(java.util.Locale.getDefault(), "%.0f°", rotationDegrees),
            handle.x,
            handle.y + 16f / pageScale,
            label
        )
    }
}
