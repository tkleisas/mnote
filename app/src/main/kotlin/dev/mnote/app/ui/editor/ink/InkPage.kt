package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.core.graphics.withMatrix
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.render.ImageBlockRenderer
import dev.mnote.app.ui.editor.BRUSH_EPSILON_PT
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.HIGHLIGHTER_ALPHA
import dev.mnote.app.ui.editor.HIGHLIGHTER_SIZE_MULTIPLIER
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.app.ui.editor.geometry.GeometryLayer
import dev.mnote.app.ui.editor.geometry.GeometryLayerOptions
import dev.mnote.app.ui.editor.isGeometryTool
import dev.mnote.app.ui.editor.math.MathBlockLayer
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Page

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun InkPage(
    page: Page,
    pageScale: Float,
    toolConfig: InkToolConfig,
    callbacks: InkCallbacks,
    options: InkPageOptions,
    onPan: (Float, Float) -> Unit
) {
    val finishedStrokes = remember(page.id) {
        mutableStateListOf<Stroke>().apply {
            addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
        }
    }
    var lassoState by remember(page.id) { mutableStateOf(LassoState()) }
    var decodedHistoryRevision by remember(page.id) {
        mutableStateOf(options.historyRevision)
    }
    val dryInkCache = remember(page.id, pageScale, options.cacheDryInk) {
        if (options.cacheDryInk) DryInkCache() else null
    }
    DisposableEffect(dryInkCache) {
        onDispose { dryInkCache?.dispose() }
    }
    LaunchedEffect(options.historyRevision) {
        if (options.historyRevision == 0) return@LaunchedEffect
        finishedStrokes.clear()
        finishedStrokes.addAll(page.inkStrokes.mapNotNull { it.toInkStroke() })
        lassoState = LassoState()
        decodedHistoryRevision = options.historyRevision
    }
    LaunchedEffect(toolConfig.tool) {
        if (toolConfig.tool != DrawingTool.LASSO) {
            lassoState = LassoState()
        }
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
        isLiveInkTool(toolConfig.tool)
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
            strokes = finishedStrokes,
            lassoState = lassoState,
            cache = dryInkCache,
            cacheRevision = decodedHistoryRevision
        )

        when {
            options.laserActive -> LaserOverlay { x, y, visible ->
                laserCallback.value(x, y, visible)
            }

            toolConfig.tool == DrawingTool.ERASER -> EraserOverlay(
                pageScale = pageScale,
                strokes = finishedStrokes,
                shapes = page.shapes,
                onErase = callbacks.onErase,
                onEraseShapes = callbacks.onEraseShapes
            )

            toolConfig.tool == DrawingTool.LASSO -> LassoLayer(
                page = page,
                pageScale = pageScale,
                strokes = finishedStrokes,
                state = lassoState,
                callbacks = callbacks,
                onStateChange = { lassoState = it }
            )

            toolConfig.tool == DrawingTool.PAN -> PanOverlay(
                pageScale = pageScale,
                onPan = onPan
            )

            toolConfig.tool.isGeometryTool -> Unit

            else -> InkAuthoringLayer(
                pageScale = pageScale,
                brush = brush,
                finishedStrokes = finishedStrokes,
                onStrokesFinished = callbacks.onStrokesFinished
            )
        }

        GeometryLayer(
            page = page,
            pageScale = pageScale,
            options = GeometryLayerOptions(
                toolConfig = toolConfig,
                snapEnabled = options.snapEnabled,
                fillShapes = options.fillShapes,
                showMeasurements = options.showMeasurements,
                showGuides = options.showGuides,
                actions = options.geometryActions
            ),
            interactive = !options.laserActive
        )

        MathBlockLayer(
            blocks = page.mathBlocks,
            pageScale = pageScale,
            actions = options.mathActions,
            interactive = !options.laserActive && isLiveInkTool(toolConfig.tool)
        )
    }
}

private fun isLiveInkTool(tool: DrawingTool): Boolean = tool == DrawingTool.PEN || tool == DrawingTool.HIGHLIGHTER

@Composable
private fun PanOverlay(pageScale: Float, onPan: (Float, Float) -> Unit) {
    val currentOnPan by rememberUpdatedState(onPan)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pageScale) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    drag(down.id) { change ->
                        val delta = change.positionChange()
                        currentOnPan(delta.x / pageScale, delta.y / pageScale)
                        change.consume()
                    }
                    down.consume()
                }
            }
    )
}

@Composable
private fun LassoLayer(
    page: Page,
    pageScale: Float,
    strokes: androidx.compose.runtime.snapshots.SnapshotStateList<Stroke>,
    state: LassoState,
    callbacks: InkCallbacks,
    onStateChange: (LassoState) -> Unit
) {
    LassoOverlay(
        pageScale = pageScale,
        strokes = strokes,
        selectableCount = minOf(strokes.size, page.inkStrokes.size),
        state = state,
        actions = LassoActions(
            onSelectionChange = {
                onStateChange(state.copy(selection = it, dragOffset = Offset.Zero))
            },
            onDragOffsetChange = { onStateChange(state.copy(dragOffset = it)) },
            onMove = { indices, offset ->
                val updates = indices.mapNotNull { index ->
                    page.inkStrokes.getOrNull(index)?.let { stroke ->
                        translateEncodedInput(stroke.input, offset.x, offset.y)
                            ?.let { stroke.id to it }
                    }
                }.toMap()
                if (updates.isNotEmpty()) {
                    callbacks.onMoveStrokes(updates)
                }
                indices.forEach { index ->
                    strokes.getOrNull(index)
                        ?.translated(offset.x, offset.y)
                        ?.let { strokes[index] = it }
                }
                onStateChange(LassoState())
            },
            onDuplicate = { indices ->
                callbacks.onDuplicateStrokes(indices)
                onStateChange(LassoState())
            },
            onRecognize = { index ->
                callbacks.onRecognizeStroke(index)
                onStateChange(LassoState())
            },
            onDelete = { indices ->
                val inputs = indices.mapNotNull { page.inkStrokes.getOrNull(it)?.input }
                indices.sortedDescending().forEach { strokes.removeAt(it) }
                callbacks.onErase(inputs)
                onStateChange(LassoState())
            }
        )
    )
}

@Composable
private fun DryInkCanvas(
    page: Page,
    pageScale: Float,
    strokes: List<Stroke>,
    lassoState: LassoState,
    cache: DryInkCache?,
    cacheRevision: Int
) {
    val renderer = remember { CanvasStrokeRenderer.create() }
    val dryInkMatrix = remember(pageScale) {
        android.graphics.Matrix().apply {
            setScale(pageScale, pageScale)
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Ink renders dry geometry in stroke/page space. The canvas must receive
        // the page-to-screen transform as well as the renderer; otherwise
        // finished strokes draw at page-unit size and collapse toward the origin.
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val selected = lassoState.selection?.indices.orEmpty()

        if (cache == null) {
            drawPageBackground(template = page.background, pageScale = pageScale)
            ImageBlockRenderer.draw(
                canvas = nativeCanvas,
                images = page.images,
                scale = pageScale
            )
            strokes.forEachIndexed { index, stroke ->
                val matrix = matrixFor(
                    index = index,
                    selected = selected,
                    coordinateMatrix = dryInkMatrix,
                    pageScale = pageScale,
                    dragOffset = lassoState.dragOffset
                )
                nativeCanvas.withMatrix(matrix) {
                    renderer.draw(this, stroke, matrix)
                }
            }
        } else {
            cache.ensure(
                page = page,
                pageScale = pageScale,
                historyRevision = cacheRevision,
                strokes = strokes,
                persistedCount = page.inkStrokes.size
            )
            cache.draw(nativeCanvas)
            for (index in page.inkStrokes.size until strokes.size) {
                val matrix = matrixFor(
                    index = index,
                    selected = selected,
                    coordinateMatrix = dryInkMatrix,
                    pageScale = pageScale,
                    dragOffset = lassoState.dragOffset
                )
                nativeCanvas.withMatrix(matrix) {
                    renderer.draw(this, strokes[index], matrix)
                }
            }
        }
    }
}

private fun matrixFor(
    index: Int,
    selected: Set<Int>,
    coordinateMatrix: android.graphics.Matrix,
    pageScale: Float,
    dragOffset: Offset
): android.graphics.Matrix = if (index in selected && dragOffset != Offset.Zero) {
    android.graphics.Matrix(coordinateMatrix).apply {
        postTranslate(dragOffset.x * pageScale, dragOffset.y * pageScale)
    }
} else {
    coordinateMatrix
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
