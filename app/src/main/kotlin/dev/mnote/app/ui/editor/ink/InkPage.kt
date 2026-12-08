package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withMatrix
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.ui.editor.BRUSH_EPSILON_PT
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.HIGHLIGHTER_ALPHA
import dev.mnote.app.ui.editor.HIGHLIGHTER_SIZE_MULTIPLIER
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Page

@Composable
internal fun InkPage(
    page: Page,
    pageScale: Float,
    toolConfig: InkToolConfig,
    onStrokesFinished: (List<NewInkStroke>) -> Unit,
    onErase: (List<ByteArray>) -> Unit
) {
    val finishedStrokes = remember(page.id) {
        mutableStateListOf<Stroke>().apply {
            addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
        }
    }
    val renderer = remember { CanvasStrokeRenderer.create() }
    val brush = remember(toolConfig) {
        createBrush(
            tool = toolConfig.tool,
            colorArgb = toolConfig.colorArgb,
            sizePt = toolConfig.sizePt
        )
    }
    val dryInkMatrix = remember(pageScale) {
        android.graphics.Matrix().apply {
            setScale(pageScale, pageScale)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPageBackground(template = page.background, pageScale = pageScale)

            // Ink renders dry geometry in stroke/page space. The canvas must
            // receive the page-to-screen transform as well as the renderer;
            // otherwise finished strokes are drawn at page-unit size and
            // collapse toward the page origin.
            val nativeCanvas = drawContext.canvas.nativeCanvas
            finishedStrokes.forEach { stroke ->
                nativeCanvas.withMatrix(dryInkMatrix) {
                    renderer.draw(this, stroke, dryInkMatrix)
                }
            }
        }

        if (toolConfig.tool == DrawingTool.ERASER) {
            EraserOverlay(
                pageScale = pageScale,
                strokes = finishedStrokes,
                onErase = onErase
            )
        } else {
            InkAuthoringLayer(
                pageScale = pageScale,
                brush = brush,
                finishedStrokes = finishedStrokes,
                onStrokesFinished = onStrokesFinished
            )
        }
    }
}

@Composable
private fun InkAuthoringLayer(
    pageScale: Float,
    brush: Brush,
    finishedStrokes: MutableList<Stroke>,
    onStrokesFinished: (List<NewInkStroke>) -> Unit
) {
    val pointerToPage = remember(pageScale) {
        Matrix().apply {
            scale(1f / pageScale, 1f / pageScale)
        }
    }
    val identity = remember { Matrix() }
    // Ink keeps the pointer handler that was created with the surface, so a
    // changed brush must be read through a live state instead of captured once.
    val liveBrush = rememberUpdatedState(brush)

    InProgressStrokes(
        defaultBrush = brush,
        nextBrush = { liveBrush.value },
        pointerEventToWorldTransform = pointerToPage,
        strokeToWorldTransform = identity,
        onStrokesFinished = { strokes ->
            val newStrokes = strokes.mapNotNull { stroke ->
                finishedStrokes.add(stroke)
                runCatching { stroke.toNewInkStroke() }.getOrNull()
            }
            if (newStrokes.isNotEmpty()) {
                onStrokesFinished(newStrokes)
            }
        }
    )
}

private fun createBrush(tool: DrawingTool, colorArgb: Int, sizePt: Float): Brush {
    val highlighter = tool == DrawingTool.HIGHLIGHTER
    val family = if (highlighter) {
        StockBrushes.highlighter()
    } else {
        StockBrushes.pressurePen()
    }
    val color = if (highlighter) {
        Color(colorArgb).copy(alpha = HIGHLIGHTER_ALPHA).toArgb()
    } else {
        colorArgb
    }
    val size = if (highlighter) sizePt * HIGHLIGHTER_SIZE_MULTIPLIER else sizePt
    return Brush.createWithColorIntArgb(
        family = family,
        colorIntArgb = color,
        size = size,
        epsilon = BRUSH_EPSILON_PT
    )
}
