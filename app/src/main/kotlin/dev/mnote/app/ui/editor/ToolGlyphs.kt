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

@Composable
internal fun ToolGlyph(tool: DrawingTool, tint: Color) {
    Canvas(modifier = Modifier.size(30.dp)) {
        when (tool) {
            DrawingTool.PEN -> drawPenGlyph(tint)
            DrawingTool.HIGHLIGHTER -> drawHighlighterGlyph(tint)
            DrawingTool.ERASER -> drawEraserGlyph(tint)
            DrawingTool.LASSO -> drawLassoGlyph(tint)
            DrawingTool.PAN -> drawPanGlyph(tint)
        }
    }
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
