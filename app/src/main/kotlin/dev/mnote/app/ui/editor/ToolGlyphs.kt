@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

@Suppress("CyclomaticComplexMethod")
@Composable
internal fun ToolGlyph(tool: DrawingTool, tint: Color) {
    Canvas(modifier = Modifier.size(30.dp)) {
        when (tool) {
            DrawingTool.PEN -> drawPenGlyph(tint)
            DrawingTool.HIGHLIGHTER -> drawHighlighterGlyph(tint)
            DrawingTool.ERASER -> drawEraserGlyph(tint)
            DrawingTool.LASSO -> drawLassoGlyph(tint)
            DrawingTool.PAN -> drawPanGlyph(tint)
            DrawingTool.SELECT -> drawSelectGlyph(tint)
            DrawingTool.EDIT_POINTS -> drawEditPointsGlyph(tint)
            DrawingTool.LINE -> drawLineGlyph(tint)
            DrawingTool.ARROW -> drawArrowGlyph(tint)
            DrawingTool.RECTANGLE -> drawRectangleGlyph(tint)
            DrawingTool.ELLIPSE -> drawEllipseGlyph(tint)
            DrawingTool.CIRCLE -> drawCircleGlyph(tint)
            DrawingTool.POLYGON -> drawPolygonGlyph(tint)
            DrawingTool.ARC -> drawArcGlyph(tint)
            DrawingTool.ANGLE -> drawAngleGlyph(tint)
            DrawingTool.POINT -> drawPointGlyph(tint)
            DrawingTool.LABEL -> drawLabelGlyph(tint)
        }
    }
}

private fun DrawScope.drawSelectGlyph(tint: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.28f, size.height * 0.16f)
        lineTo(size.width * 0.28f, size.height * 0.76f)
        lineTo(size.width * 0.45f, size.height * 0.60f)
        lineTo(size.width * 0.58f, size.height * 0.88f)
        lineTo(size.width * 0.70f, size.height * 0.80f)
        lineTo(size.width * 0.56f, size.height * 0.54f)
        lineTo(size.width * 0.78f, size.height * 0.50f)
        close()
    }
    drawPath(path, tint.copy(alpha = 0.22f))
    drawPath(path, tint, style = Stroke(width = 2.2.dp.toPx()))
}

private fun DrawScope.drawEditPointsGlyph(tint: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.22f, size.height * 0.74f)
        lineTo(size.width * 0.50f, size.height * 0.26f)
        lineTo(size.width * 0.80f, size.height * 0.66f)
    }
    drawPath(path, tint.copy(alpha = 0.5f), style = Stroke(width = 2.dp.toPx()))
    listOf(
        Offset(size.width * 0.22f, size.height * 0.74f),
        Offset(size.width * 0.50f, size.height * 0.26f),
        Offset(size.width * 0.80f, size.height * 0.66f)
    ).forEach { point ->
        drawCircle(Color.White, radius = 4.dp.toPx(), center = point)
        drawCircle(tint, radius = 4.dp.toPx(), center = point, style = Stroke(2.dp.toPx()))
    }
}

private fun DrawScope.drawLineGlyph(tint: Color) {
    drawLine(
        tint,
        Offset(size.width * 0.16f, size.height * 0.82f),
        Offset(size.width * 0.84f, size.height * 0.18f),
        2.6.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawArrowGlyph(tint: Color) {
    val start = Offset(size.width * 0.14f, size.height * 0.84f)
    val end = Offset(size.width * 0.82f, size.height * 0.20f)
    drawLine(tint, start, end, 2.4.dp.toPx(), cap = StrokeCap.Round)
    val head = Path().apply {
        moveTo(end.x, end.y)
        lineTo(size.width * 0.64f, size.height * 0.22f)
        lineTo(size.width * 0.80f, size.height * 0.38f)
        close()
    }
    drawPath(head, tint)
}

private fun DrawScope.drawRectangleGlyph(tint: Color) {
    drawRect(
        color = tint,
        topLeft = Offset(size.width * 0.18f, size.height * 0.24f),
        size = Size(size.width * 0.64f, size.height * 0.52f),
        style = Stroke(width = 2.2.dp.toPx())
    )
}

private fun DrawScope.drawEllipseGlyph(tint: Color) {
    drawOval(
        color = tint,
        topLeft = Offset(size.width * 0.14f, size.height * 0.26f),
        size = Size(size.width * 0.72f, size.height * 0.48f),
        style = Stroke(width = 2.2.dp.toPx())
    )
}

private fun DrawScope.drawCircleGlyph(tint: Color) {
    drawCircle(
        color = tint,
        radius = size.minDimension * 0.32f,
        center = Offset(size.width / 2f, size.height / 2f),
        style = Stroke(width = 2.2.dp.toPx())
    )
}

private fun DrawScope.drawPolygonGlyph(tint: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.50f, size.height * 0.14f)
        lineTo(size.width * 0.86f, size.height * 0.38f)
        lineTo(size.width * 0.72f, size.height * 0.82f)
        lineTo(size.width * 0.28f, size.height * 0.82f)
        lineTo(size.width * 0.14f, size.height * 0.38f)
        close()
    }
    drawPath(path, tint, style = Stroke(width = 2.2.dp.toPx()))
}

private fun DrawScope.drawArcGlyph(tint: Color) {
    drawArc(
        color = tint,
        startAngle = 200f,
        sweepAngle = 220f,
        useCenter = false,
        topLeft = Offset(size.width * 0.16f, size.height * 0.18f),
        size = Size(size.width * 0.68f, size.height * 0.68f),
        style = Stroke(width = 2.4.dp.toPx())
    )
}

private fun DrawScope.drawAngleGlyph(tint: Color) {
    val vertex = Offset(size.width * 0.18f, size.height * 0.82f)
    drawLine(tint, vertex, Offset(size.width * 0.86f, size.height * 0.82f), 2.3.dp.toPx())
    drawLine(tint, vertex, Offset(size.width * 0.62f, size.height * 0.18f), 2.3.dp.toPx())
    drawArc(
        color = tint,
        startAngle = -65f,
        sweepAngle = 65f,
        useCenter = false,
        topLeft = Offset(vertex.x, vertex.y - size.width * 0.28f),
        size = Size(size.width * 0.28f, size.width * 0.28f),
        style = Stroke(width = 2.dp.toPx())
    )
}

private fun DrawScope.drawPointGlyph(tint: Color) {
    drawCircle(tint, radius = 3.2.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
    drawCircle(
        color = tint.copy(alpha = 0.5f),
        radius = 9.dp.toPx(),
        center = Offset(size.width / 2f, size.height / 2f),
        style = Stroke(width = 1.6.dp.toPx())
    )
}

private fun DrawScope.drawLabelGlyph(tint: Color) {
    val stroke = 2.4.dp.toPx()
    drawLine(
        tint,
        Offset(size.width * 0.30f, size.height * 0.82f),
        Offset(size.width * 0.48f, size.height * 0.18f),
        stroke
    )
    drawLine(
        tint,
        Offset(size.width * 0.48f, size.height * 0.18f),
        Offset(size.width * 0.66f, size.height * 0.82f),
        stroke
    )
    drawLine(
        tint,
        Offset(size.width * 0.37f, size.height * 0.57f),
        Offset(size.width * 0.60f, size.height * 0.57f),
        stroke
    )
}

private fun DrawScope.drawPenGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    rotate(degrees = -45f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.25f),
            topLeft = Offset(width * 0.26f, height * 0.43f),
            size = Size(width * 0.44f, height * 0.14f),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        drawRect(
            color = tint,
            topLeft = Offset(width * 0.70f, height * 0.42f),
            size = Size(width * 0.12f, height * 0.16f)
        )
        val nib = Path().apply {
            moveTo(width * 0.82f, height * 0.42f)
            lineTo(width * 0.94f, height * 0.50f)
            lineTo(width * 0.82f, height * 0.58f)
            close()
        }
        drawPath(path = nib, color = tint)
    }
}

private fun DrawScope.drawHighlighterGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    rotate(degrees = -45f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.35f),
            topLeft = Offset(width * 0.18f, height * 0.37f),
            size = Size(width * 0.50f, height * 0.26f),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRect(
            color = tint,
            topLeft = Offset(width * 0.68f, height * 0.40f),
            size = Size(width * 0.16f, height * 0.20f)
        )
    }
    drawLine(
        color = tint.copy(alpha = 0.35f),
        start = Offset(width * 0.12f, height * 0.86f),
        end = Offset(width * 0.52f, height * 0.86f),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawLassoGlyph(tint: Color) {
    drawOval(
        color = tint,
        topLeft = Offset(size.width * 0.16f, size.height * 0.18f),
        size = Size(size.width * 0.56f, size.height * 0.48f),
        style = Stroke(width = 2.4.dp.toPx())
    )
    drawLine(
        color = tint,
        start = Offset(size.width * 0.58f, size.height * 0.62f),
        end = Offset(size.width * 0.82f, size.height * 0.86f),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawPanGlyph(tint: Color) {
    val stroke = 2.4.dp.toPx()
    val width = size.width
    val height = size.height
    drawLine(tint, Offset(width * 0.18f, height * 0.5f), Offset(width * 0.82f, height * 0.5f), stroke)
    drawLine(tint, Offset(width * 0.5f, height * 0.18f), Offset(width * 0.5f, height * 0.82f), stroke)
    drawLine(tint, Offset(width * 0.18f, height * 0.5f), Offset(width * 0.30f, height * 0.38f), stroke)
    drawLine(tint, Offset(width * 0.18f, height * 0.5f), Offset(width * 0.30f, height * 0.62f), stroke)
    drawLine(tint, Offset(width * 0.82f, height * 0.5f), Offset(width * 0.70f, height * 0.38f), stroke)
    drawLine(tint, Offset(width * 0.82f, height * 0.5f), Offset(width * 0.70f, height * 0.62f), stroke)
    drawLine(tint, Offset(width * 0.5f, height * 0.18f), Offset(width * 0.38f, height * 0.30f), stroke)
    drawLine(tint, Offset(width * 0.5f, height * 0.18f), Offset(width * 0.62f, height * 0.30f), stroke)
    drawLine(tint, Offset(width * 0.5f, height * 0.82f), Offset(width * 0.38f, height * 0.70f), stroke)
    drawLine(tint, Offset(width * 0.5f, height * 0.82f), Offset(width * 0.62f, height * 0.70f), stroke)
}

private fun DrawScope.drawEraserGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    val stroke = 2.4.dp.toPx()
    rotate(degrees = -25f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.2f),
            topLeft = Offset(width * 0.18f, height * 0.38f),
            size = Size(width * 0.64f, height * 0.30f),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(width * 0.18f, height * 0.38f),
            size = Size(width * 0.64f, height * 0.30f),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = Offset(width * 0.50f, height * 0.38f),
            end = Offset(width * 0.50f, height * 0.68f),
            strokeWidth = stroke
        )
    }
}
