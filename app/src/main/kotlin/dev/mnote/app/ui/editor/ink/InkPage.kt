package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    callbacks: InkCallbacks,
    options: InkPageOptions
) {
    val finishedStrokes = remember(page.id) {
        mutableStateListOf<Stroke>().apply {
            addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
        }
    }
    LaunchedEffect(options.historyRevision) {
        if (options.historyRevision == 0) return@LaunchedEffect
        finishedStrokes.clear()
        finishedStrokes.addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
    }
    val brush = remember(toolConfig) {
        createBrush(
            tool = toolConfig.tool,
            colorArgb = toolConfig.colorArgb,
            sizePt = toolConfig.sizePt
        )
    }
    val liveInkCallback = rememberUpdatedState(callbacks.onLiveInk)
    val laserCallback = rememberUpdatedState(callbacks.onLaser)
    val observer = if (
        options.liveInkEnabled &&
        !options.laserActive &&
        toolConfig.tool != DrawingTool.ERASER
    ) {
        Modifier.liveInkObserver(page.spec.widthPt, toolConfig) { event ->
            liveInkCallback.value(event)
        }
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxSize().then(observer)) {
        DryInkCanvas(
            page = page,
            pageScale = pageScale,
            strokes = finishedStrokes
        )

        when {
            options.laserActive -> LaserOverlay { x, y, visible ->
                laserCallback.value(x, y, visible)
            }

            toolConfig.tool == DrawingTool.ERASER -> EraserOverlay(
                pageScale = pageScale,
                strokes = finishedStrokes,
                onErase = callbacks.onErase
            )

            else -> InkAuthoringLayer(
                pageScale = pageScale,
                brush = brush,
                finishedStrokes = finishedStrokes,
                onStrokesFinished = callbacks.onStrokesFinished
            )
        }
    }
}

@Composable
private fun DryInkCanvas(page: Page, pageScale: Float, strokes: List<Stroke>) {
    val renderer = remember { CanvasStrokeRenderer.create() }
    val dryInkMatrix = remember(pageScale) {
        android.graphics.Matrix().apply {
            setScale(pageScale, pageScale)
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawPageBackground(template = page.background, pageScale = pageScale)

        // Ink renders dry geometry in stroke/page space. The canvas must receive
        // the page-to-screen transform as well as the renderer; otherwise
        // finished strokes draw at page-unit size and collapse toward the origin.
        val nativeCanvas = drawContext.canvas.nativeCanvas
        strokes.forEach { stroke ->
            nativeCanvas.withMatrix(dryInkMatrix) {
                renderer.draw(this, stroke, dryInkMatrix)
            }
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
