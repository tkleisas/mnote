@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.mnote.core.model.PageTemplate

private const val MM_TO_PT = 72f / 25.4f
private const val GRID_SPACING_MM = 5f
private const val LINE_SPACING_MM = 8f
private val DotColor = Color(0xFFD2CCC0)
private val LineColor = Color(0xFFE3DDD2)
private val AxisColor = Color(0xFFC4BDB0)

internal fun DrawScope.drawPageBackground(template: PageTemplate, pageScale: Float) {
    drawRect(Color.White)

    when (template) {
        PageTemplate.BLANK -> Unit

        PageTemplate.DOTTED -> drawDotGrid(pageScale)

        PageTemplate.GRID -> drawGrid(pageScale, LineColor)

        PageTemplate.LINED -> drawLines(pageScale)

        PageTemplate.AXES -> {
            drawGrid(pageScale, LineColor)
            drawAxes()
        }
    }
}

private fun DrawScope.drawDotGrid(pageScale: Float) {
    val step = GRID_SPACING_MM * MM_TO_PT * pageScale
    val radius = 0.7.dp.toPx()
    var x = step
    while (x < size.width) {
        var y = step
        while (y < size.height) {
            drawCircle(color = DotColor, radius = radius, center = Offset(x, y))
            y += step
        }
        x += step
    }
}

private fun DrawScope.drawGrid(pageScale: Float, color: Color) {
    val step = GRID_SPACING_MM * MM_TO_PT * pageScale
    val strokeWidth = 0.5.dp.toPx()

    var x = step
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth)
        x += step
    }

    var y = step
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth)
        y += step
    }
}

private fun DrawScope.drawLines(pageScale: Float) {
    val step = LINE_SPACING_MM * MM_TO_PT * pageScale
    val strokeWidth = 0.5.dp.toPx()

    var y = step
    while (y < size.height) {
        drawLine(LineColor, Offset(0f, y), Offset(size.width, y), strokeWidth)
        y += step
    }
}

private fun DrawScope.drawAxes() {
    val strokeWidth = 1.dp.toPx()
    drawLine(
        color = AxisColor,
        start = Offset(size.width / 2f, 0f),
        end = Offset(size.width / 2f, size.height),
        strokeWidth = strokeWidth
    )
    drawLine(
        color = AxisColor,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = strokeWidth
    )
}
