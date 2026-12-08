package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Page

@Composable
internal fun InkPage(page: Page, pageScale: Float, onStrokeFinished: (NewInkStroke) -> Unit) {
    val finishedStrokes = remember(page.id) {
        mutableStateListOf<Stroke>().apply {
            addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
        }
    }
    val renderer = remember { CanvasStrokeRenderer.create() }
    val defaultBrush = remember { defaultPenBrush() }
    val dryInkMatrix = remember(pageScale) {
        android.graphics.Matrix().apply {
            setScale(pageScale, pageScale)
        }
    }
    val pointerToPage = remember(pageScale) {
        Matrix().apply {
            scale(1f / pageScale, 1f / pageScale)
        }
    }
    val identity = remember { Matrix() }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPageBackground(template = page.background, pageScale = pageScale)

            val nativeCanvas = drawContext.canvas.nativeCanvas
            finishedStrokes.forEach { stroke ->
                nativeCanvas.withSave {
                    renderer.draw(this, stroke, dryInkMatrix)
                }
            }
        }

        InProgressStrokes(
            defaultBrush = defaultBrush,
            pointerEventToWorldTransform = pointerToPage,
            strokeToWorldTransform = identity,
            onStrokesFinished = { strokes ->
                strokes.forEach { stroke ->
                    finishedStrokes.add(stroke)
                    runCatching { stroke.toNewInkStroke() }
                        .onSuccess(onStrokeFinished)
                }
            }
        )
    }
}

private fun defaultPenBrush(): Brush = Brush.createWithColorIntArgb(
    family = StockBrushes.pressurePen(),
    colorIntArgb = BrushSpec.DEFAULT_INK_COLOR,
    size = BrushSpec.DEFAULT_PEN_SIZE_PT,
    epsilon = BrushSpec.DEFAULT_EPSILON_PT
)
