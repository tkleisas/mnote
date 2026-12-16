@file:Suppress("LongMethod", "LongParameterList", "MagicNumber")

package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withMatrix
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.R
import dev.mnote.app.kernel.staleMathResultIds
import dev.mnote.app.plot.stalePlotIds
import dev.mnote.app.render.PageContentRenderer
import dev.mnote.app.ui.editor.BRUSH_EPSILON_PT
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.HIGHLIGHTER_ALPHA
import dev.mnote.app.ui.editor.HIGHLIGHTER_SIZE_MULTIPLIER
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.app.ui.editor.formula.FormulaGhostOverlay
import dev.mnote.app.ui.editor.geometry.GeometryLayer
import dev.mnote.app.ui.editor.geometry.GeometryLayerOptions
import dev.mnote.app.ui.editor.image.ImageBlockInteraction
import dev.mnote.app.ui.editor.image.ImageBlockLayer
import dev.mnote.app.ui.editor.isGeometryTool
import dev.mnote.app.ui.editor.math.MathBlockInteraction
import dev.mnote.app.ui.editor.math.MathBlockLayer
import dev.mnote.app.ui.editor.plot.PlotBlockInteraction
import dev.mnote.app.ui.editor.plot.PlotBlockLayer
import dev.mnote.core.model.ItemId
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
    val decodedStrokes = remember(page.inkStrokes, options.historyRevision) {
        page.inkStrokes.mapNotNull { stroke ->
            stroke.toInkStroke()?.let { stroke.id to it }
        }.toMap()
    }
    val indexById = remember(page.inkStrokes) {
        page.inkStrokes.withIndex().associate { it.value.id to it.index }
    }
    val persistedDecodedCount = decodedStrokes.size
    var geometryPreviewId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    var mathPreviewId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    var imagePreviewId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    var plotPreviewId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    var lassoState by remember(page.id) { mutableStateOf(LassoState()) }
    var selectedGroupId by remember(page.id) { mutableStateOf<String?>(null) }
    var drillInMemberId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    val lassoPreview = lassoState.selection?.takeIf {
        lassoState.dragOffset != Offset.Zero ||
            lassoState.rotationDegrees != 0f ||
            lassoState.scale != 1f
    }
    val lassoPreviewKey = lassoPreview?.hashCode() ?: 0
    val contentSignature = remember(
        page,
        options.showMeasurements,
        geometryPreviewId,
        mathPreviewId,
        imagePreviewId,
        plotPreviewId,
        lassoPreviewKey
    ) {
        page.contentSignature(
            showMeasurements = options.showMeasurements,
            geometryPreviewId = geometryPreviewId,
            mathPreviewId = mathPreviewId,
            imagePreviewId = imagePreviewId,
            plotPreviewId = plotPreviewId,
            lassoPreviewKey = lassoPreviewKey
        )
    }
    val finishedStrokes = remember(page.id) {
        mutableStateListOf<Stroke>().apply { addAll(decodedStrokes.values) }
    }
    var decodedHistoryRevision by remember(page.id) {
        mutableStateOf(options.historyRevision)
    }
    val contentCache = remember(page.id, pageScale, options.cachePageContent) {
        if (options.cachePageContent) PageContentCache() else null
    }
    DisposableEffect(contentCache) {
        onDispose { contentCache?.dispose() }
    }
    LaunchedEffect(options.historyRevision, decodedStrokes) {
        if (options.historyRevision == 0) return@LaunchedEffect
        finishedStrokes.clear()
        finishedStrokes.addAll(decodedStrokes.values)
        lassoState = LassoState()
        decodedHistoryRevision = options.historyRevision
    }
    LaunchedEffect(toolConfig.tool) {
        if (toolConfig.tool != DrawingTool.LASSO &&
            toolConfig.tool != DrawingTool.SELECT
        ) {
            lassoState = LassoState()
        }
        if (toolConfig.tool != DrawingTool.SELECT) {
            selectedGroupId = null
            drillInMemberId = null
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

    fun selectGroup(groupId: String) {
        val selection = buildGroupSelection(page, finishedStrokes, groupId) ?: return
        selectedGroupId = groupId
        drillInMemberId = null
        lassoState = LassoState(selection = selection)
    }

    fun clearGroupSelection() {
        selectedGroupId = null
        lassoState = LassoState()
    }

    fun transformGroup(selection: LassoSelection, dx: Float, dy: Float, degrees: Float, scale: Float = 1f) {
        val centerX = selection.bounds.centerX
        val centerY = selection.bounds.centerY
        selection.indices.forEach { index ->
            finishedStrokes.getOrNull(index)
                ?.transformed(centerX, centerY, degrees, dx, dy, scale)
                ?.let { finishedStrokes[index] = it }
        }
        if (scale != 1f) {
            callbacks.onScaleSelection(selection, scale)
        } else {
            callbacks.onTransformSelection(selection, dx, dy, degrees)
        }
        clearGroupSelection()
    }

    fun deleteGroupSelection(selection: LassoSelection) {
        selection.indices.sortedDescending().forEach { finishedStrokes.removeAt(it) }
        callbacks.onDeleteSelection(selection)
        clearGroupSelection()
    }

    fun drillIntoMember(memberId: ItemId) {
        clearGroupSelection()
        drillInMemberId = memberId
    }

    fun consumedDrillIn(memberId: ItemId) {
        if (drillInMemberId == memberId) drillInMemberId = null
    }

    val mathDrillId = drillInMemberId?.takeIf { id -> page.mathBlocks.any { it.id == id } }
    val imageDrillId = drillInMemberId?.takeIf { id -> page.images.any { it.id == id } }
    val plotDrillId = drillInMemberId?.takeIf { id -> page.plots.any { it.id == id } }
    val shapeDrillId = drillInMemberId?.takeIf { id -> page.shapes.any { it.id == id } }

    val visibleMath = page.mathBlocks.filterNot { it.id in page.hiddenIds }
    val visibleImages = page.images.filterNot { it.id in page.hiddenIds }
    val visiblePlots = page.plots.filterNot { it.id in page.hiddenIds }
    val visibleShapes = page.shapes.filterNot { it.id in page.hiddenIds }
    val geometryPage = if (page.hiddenIds.isEmpty()) {
        page
    } else {
        page.copy(shapes = visibleShapes)
    }

    Box(modifier = Modifier.fillMaxSize().then(observer)) {
        PageContentCanvas(
            page = page,
            pageScale = pageScale,
            strokes = finishedStrokes,
            decodedStrokes = decodedStrokes,
            indexById = indexById,
            persistedDecodedCount = persistedDecodedCount,
            contentSignature = contentSignature,
            showMeasurements = options.showMeasurements,
            excludedShapeIds = setOfNotNull(geometryPreviewId) +
                lassoPreview?.shapeIds.orEmpty(),
            excludedMathIds = setOfNotNull(mathPreviewId) +
                lassoPreview?.mathIds.orEmpty(),
            excludedImageIds = setOfNotNull(imagePreviewId) +
                lassoPreview?.imageIds.orEmpty(),
            excludedPlotIds = setOfNotNull(plotPreviewId) + lassoPreview?.plotIds.orEmpty(),
            lassoState = lassoState,
            cache = contentCache,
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
                showMeasurements = options.showMeasurements,
                onStateChange = { lassoState = it }
            )

            toolConfig.tool == DrawingTool.PAN -> PanOverlay(
                pageScale = pageScale,
                onPan = onPan
            )

            toolConfig.tool == DrawingTool.SELECT -> InkGroupTapLayer(
                pageScale = pageScale,
                strokes = finishedStrokes,
                inkIds = page.inkStrokes.map { it.id },
                groupIds = page.groupIds,
                hiddenIds = page.hiddenIds,
                onGroupTap = ::selectGroup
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
            page = geometryPage,
            pageScale = pageScale,
            options = GeometryLayerOptions(
                toolConfig = toolConfig,
                snapEnabled = options.snapEnabled,
                fillShapes = options.fillShapes,
                showMeasurements = options.showMeasurements,
                showGuides = options.showGuides,
                actions = options.geometryActions
            ),
            drawContent = false,
            onPreviewIdChanged = { geometryPreviewId = it },
            interactive = !options.laserActive,
            externalSelectedId = shapeDrillId,
            onExternalSelectionConsumed = { shapeDrillId?.let(::consumedDrillIn) },
            onGroupTap = ::selectGroup
        )

        ImageBlockLayer(
            images = visibleImages.filterNot { it.isPageBackground(page) },
            pageScale = pageScale,
            actions = options.imageActions,
            interactive = !options.laserActive &&
                (
                    toolConfig.tool == DrawingTool.SELECT ||
                        toolConfig.tool == DrawingTool.PAN
                    ),
            interaction = if (toolConfig.tool == DrawingTool.PAN) {
                ImageBlockInteraction.MOVE
            } else {
                ImageBlockInteraction.EDIT
            },
            drawContent = false,
            onPreviewIdChanged = { imagePreviewId = it },
            groupIds = page.groupIds,
            lockedIds = page.lockedIds,
            onGroupTap = ::selectGroup,
            externalSelectedId = imageDrillId,
            onExternalSelectionConsumed = { imageDrillId?.let(::consumedDrillIn) }
        )

        PlotBlockLayer(
            plots = visiblePlots,
            pageScale = pageScale,
            actions = options.plotActions,
            interactive = !options.laserActive &&
                (
                    toolConfig.tool == DrawingTool.SELECT ||
                        toolConfig.tool == DrawingTool.PAN
                    ),
            interaction = if (toolConfig.tool == DrawingTool.PAN) {
                PlotBlockInteraction.MOVE
            } else {
                PlotBlockInteraction.EDIT
            },
            drawContent = false,
            stalePlotIds = page.stalePlotIds(),
            onPreviewIdChanged = { plotPreviewId = it },
            groupIds = page.groupIds,
            lockedIds = page.lockedIds,
            onGroupTap = ::selectGroup,
            externalSelectedId = plotDrillId,
            onExternalSelectionConsumed = { plotDrillId?.let(::consumedDrillIn) }
        )

        MathBlockLayer(
            blocks = visibleMath,
            pageScale = pageScale,
            actions = options.mathActions,
            staleIds = page.staleMathResultIds(),
            interactive = !options.laserActive &&
                (
                    toolConfig.tool == DrawingTool.SELECT ||
                        toolConfig.tool == DrawingTool.PAN
                    ),
            interaction = if (toolConfig.tool == DrawingTool.PAN) {
                MathBlockInteraction.MOVE
            } else {
                MathBlockInteraction.EDIT
            },
            drawContent = false,
            showDelete = options.formulaAssistEnabled,
            onPreviewIdChanged = { mathPreviewId = it },
            groupIds = page.groupIds,
            lockedIds = page.lockedIds,
            onGroupTap = ::selectGroup,
            externalSelectedId = mathDrillId,
            onExternalSelectionConsumed = { mathDrillId?.let(::consumedDrillIn) }
        )

        if (toolConfig.tool == DrawingTool.SELECT &&
            selectedGroupId != null &&
            lassoState.selection != null
        ) {
            LassoOverlay(
                pageScale = pageScale,
                strokes = finishedStrokes,
                selectableCount = minOf(finishedStrokes.size, page.inkStrokes.size),
                state = lassoState,
                mathBlocks = visibleMath,
                images = visibleImages.filterNot { it.isPageBackground(page) },
                shapes = visibleShapes,
                plots = visiblePlots,
                inkIds = page.inkStrokes.map { it.id },
                groupIds = page.groupIds,
                lockedIds = page.lockedIds,
                hiddenIds = page.hiddenIds,
                opacities = page.opacities,
                showMeasurements = options.showMeasurements,
                allowLasso = false,
                allowSelectionTap = true,
                actions = LassoActions(
                    onSelectionChange = {},
                    onDragOffsetChange = { lassoState = lassoState.copy(dragOffset = it) },
                    onRotationChange = { degrees ->
                        lassoState = lassoState.copy(
                            dragOffset = Offset.Zero,
                            rotationDegrees = degrees
                        )
                    },
                    onScaleChange = { scale ->
                        lassoState = lassoState.copy(
                            dragOffset = Offset.Zero,
                            scale = scale
                        )
                    },
                    onTransform = { selection, dx, dy, degrees ->
                        transformGroup(selection, dx, dy, degrees)
                    },
                    onScale = { selection, scale ->
                        transformGroup(selection, 0f, 0f, 0f, scale)
                    },
                    onDelete = ::deleteGroupSelection,
                    onUngroup = {
                        callbacks.onUngroupSelection(it)
                        clearGroupSelection()
                    },
                    onDrillIn = ::drillIntoMember,
                    onClearSelection = ::clearGroupSelection,
                    onDuplicateSelection = { selection ->
                        callbacks.onDuplicateSelection(selection)
                        clearGroupSelection()
                    },
                    onSetLocked = callbacks.onSetLocked,
                    onHide = { selection ->
                        callbacks.onHideSelection(selection)
                        clearGroupSelection()
                    },
                    onSetOpacity = callbacks.onSetOpacity
                )
            )
        }

        options.formulaGhost
            ?.takeIf { it.pageId == page.id }
            ?.let { ghost ->
                FormulaGhostOverlay(
                    ghost = ghost,
                    pageScale = pageScale,
                    actions = options.formulaGhostActions
                )
            }
        if (page.hiddenIds.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .testTag("show-hidden")
                    .clickable { callbacks.onShowHidden() },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = stringResource(
                        R.string.show_hidden_objects,
                        page.hiddenIds.size
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun isLiveInkTool(tool: DrawingTool): Boolean = tool == DrawingTool.PEN || tool == DrawingTool.HIGHLIGHTER

private fun dev.mnote.core.model.ImageBlock.isPageBackground(page: Page): Boolean = x <= PAGE_BACKGROUND_TOLERANCE_PT &&
    y <= PAGE_BACKGROUND_TOLERANCE_PT &&
    width >= page.spec.widthPt - PAGE_BACKGROUND_TOLERANCE_PT &&
    height >= page.spec.heightPt - PAGE_BACKGROUND_TOLERANCE_PT

private const val PAGE_BACKGROUND_TOLERANCE_PT = 1f

@Composable
private fun InkGroupTapLayer(
    pageScale: Float,
    strokes: List<Stroke>,
    inkIds: List<ItemId>,
    groupIds: Map<ItemId, String>,
    hiddenIds: Set<ItemId>,
    onGroupTap: (String) -> Unit
) {
    val currentOnGroupTap by rememberUpdatedState(onGroupTap)
    val currentStrokes by rememberUpdatedState(strokes)
    val currentIds by rememberUpdatedState(inkIds)
    val currentGroups by rememberUpdatedState(groupIds)
    val currentHidden by rememberUpdatedState(hiddenIds)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pageScale) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val point = dev.mnote.core.model.Point(
                        x = down.position.x / pageScale,
                        y = down.position.y / pageScale
                    )
                    val hitId = currentStrokes.indices.firstOrNull { index ->
                        currentStrokes[index].pagePoints().any { candidate ->
                            kotlin.math.hypot(
                                candidate.x - point.x,
                                candidate.y - point.y
                            ) <= INK_GROUP_HIT_TOLERANCE_PT / pageScale
                        }
                    }?.let { currentIds.getOrNull(it) }
                    val groupId = hitId
                        ?.takeIf { it !in currentHidden }
                        ?.let { currentGroups[it] }
                    if (groupId != null) {
                        currentOnGroupTap(groupId)
                        down.consume()
                    }
                }
            }
    )
}

private const val INK_GROUP_HIT_TOLERANCE_PT = 14f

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
    showMeasurements: Boolean,
    onStateChange: (LassoState) -> Unit
) {
    LassoOverlay(
        pageScale = pageScale,
        strokes = strokes,
        selectableCount = minOf(strokes.size, page.inkStrokes.size),
        state = state,
        mathBlocks = page.mathBlocks.filterNot { it.id in page.hiddenIds },
        images = page.images.filterNot { it.id in page.hiddenIds || it.isPageBackground(page) },
        shapes = page.shapes.filterNot { it.id in page.hiddenIds },
        plots = page.plots.filterNot { it.id in page.hiddenIds },
        inkIds = page.inkStrokes.map { it.id },
        groupIds = page.groupIds,
        lockedIds = page.lockedIds,
        hiddenIds = page.hiddenIds,
        opacities = page.opacities,
        showMeasurements = showMeasurements,
        actions = LassoActions(
            onSelectionChange = {
                onStateChange(
                    state.copy(
                        selection = it,
                        dragOffset = Offset.Zero,
                        rotationDegrees = 0f,
                        scale = 1f
                    )
                )
            },
            onDragOffsetChange = { onStateChange(state.copy(dragOffset = it)) },
            onRotationChange = { degrees ->
                onStateChange(
                    state.copy(
                        dragOffset = Offset.Zero,
                        rotationDegrees = degrees,
                        scale = 1f
                    )
                )
            },
            onScaleChange = { scale ->
                onStateChange(
                    state.copy(
                        dragOffset = Offset.Zero,
                        rotationDegrees = 0f,
                        scale = scale
                    )
                )
            },
            onTransform = { selection, dx, dy, degrees ->
                val centerX = selection.bounds.centerX
                val centerY = selection.bounds.centerY
                selection.indices.forEach { index ->
                    strokes.getOrNull(index)
                        ?.transformed(centerX, centerY, degrees, dx, dy)
                        ?.let { strokes[index] = it }
                }
                callbacks.onTransformSelection(selection, dx, dy, degrees)
                onStateChange(LassoState())
            },
            onScale = { selection, scale ->
                val centerX = selection.bounds.centerX
                val centerY = selection.bounds.centerY
                selection.indices.forEach { index ->
                    strokes.getOrNull(index)
                        ?.transformed(centerX, centerY, 0f, 0f, 0f, scale)
                        ?.let { strokes[index] = it }
                }
                callbacks.onScaleSelection(selection, scale)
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
            onRecognizeFormula = { indices ->
                callbacks.onRecognizeFormula(indices)
                onStateChange(LassoState())
            },
            onDelete = { selection ->
                selection.indices.sortedDescending().forEach { strokes.removeAt(it) }
                callbacks.onDeleteSelection(selection)
                onStateChange(LassoState())
            },
            onGroup = { selection ->
                callbacks.onGroupSelection(selection)
                onStateChange(LassoState())
            },
            onUngroup = { selection ->
                callbacks.onUngroupSelection(selection)
                onStateChange(LassoState())
            },
            onDuplicateSelection = { selection ->
                callbacks.onDuplicateSelection(selection)
                onStateChange(LassoState())
            },
            onSetLocked = callbacks.onSetLocked,
            onHide = { selection ->
                callbacks.onHideSelection(selection)
                onStateChange(LassoState())
            },
            onSetOpacity = callbacks.onSetOpacity
        )
    )
}

@Composable
internal fun PageContentCanvas(
    page: Page,
    pageScale: Float,
    strokes: List<Stroke>,
    decodedStrokes: Map<ItemId, Stroke>,
    indexById: Map<ItemId, Int>,
    persistedDecodedCount: Int,
    contentSignature: Int,
    showMeasurements: Boolean,
    excludedShapeIds: Set<ItemId>,
    excludedMathIds: Set<ItemId>,
    excludedImageIds: Set<ItemId>,
    excludedPlotIds: Set<ItemId>,
    lassoState: LassoState,
    cache: PageContentCache?,
    cacheRevision: Int
) {
    val renderer = remember { CanvasStrokeRenderer.create() }
    val dryInkMatrix = remember(pageScale) {
        android.graphics.Matrix().apply {
            setScale(pageScale, pageScale)
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val selected = lassoState.selection?.indices.orEmpty()
        val forceLive = lassoState.dragOffset != Offset.Zero ||
            lassoState.rotationDegrees != 0f ||
            lassoState.scale != 1f

        if (cache == null || forceLive) {
            PageContentRenderer.draw(
                canvas = nativeCanvas,
                page = page,
                scale = pageScale,
                showMeasurements = showMeasurements,
                excludedShapeIds = excludedShapeIds,
                excludedMathIds = excludedMathIds,
                excludedImageIds = excludedImageIds,
                excludedPlotIds = excludedPlotIds,
                strokeFor = { decodedStrokes[it.id] },
                matrixForStroke = { stroke, base ->
                    matrixFor(
                        index = indexById[stroke.id] ?: -1,
                        selected = selected,
                        coordinateMatrix = base,
                        pageScale = pageScale,
                        dragOffset = lassoState.dragOffset,
                        rotationDegrees = lassoState.rotationDegrees,
                        scale = lassoState.scale,
                        rotationCenterX = lassoState.selection?.bounds?.centerX,
                        rotationCenterY = lassoState.selection?.bounds?.centerY
                    )
                }
            )
            drawUnpersistedStrokes(
                canvas = nativeCanvas,
                strokes = strokes,
                fromIndex = persistedDecodedCount,
                renderer = renderer,
                coordinateMatrix = dryInkMatrix
            )
        } else {
            cache.ensure(
                page = page,
                pageScale = pageScale,
                historyRevision = cacheRevision,
                signature = contentSignature,
                showMeasurements = showMeasurements,
                excludedShapeIds = excludedShapeIds,
                excludedMathIds = excludedMathIds,
                excludedImageIds = excludedImageIds,
                excludedPlotIds = excludedPlotIds,
                decodedStrokes = decodedStrokes,
                strokes = strokes,
                persistedCount = persistedDecodedCount
            )
            cache.draw(nativeCanvas)
            drawUnpersistedStrokes(
                canvas = nativeCanvas,
                strokes = strokes,
                fromIndex = persistedDecodedCount,
                renderer = renderer,
                coordinateMatrix = dryInkMatrix
            )
        }
    }
}

/**
 * Draws strokes that are finished on screen but not yet persisted. They always
 * sit above the page cache and are never part of a lasso selection, which only
 * addresses persisted page strokes.
 */
private fun drawUnpersistedStrokes(
    canvas: android.graphics.Canvas,
    strokes: List<Stroke>,
    fromIndex: Int,
    renderer: CanvasStrokeRenderer,
    coordinateMatrix: android.graphics.Matrix
) {
    for (index in fromIndex until strokes.size) {
        canvas.withMatrix(coordinateMatrix) {
            renderer.draw(this, strokes[index], coordinateMatrix)
        }
    }
}

private fun Page.contentSignature(
    showMeasurements: Boolean,
    geometryPreviewId: ItemId?,
    mathPreviewId: ItemId?,
    imagePreviewId: ItemId?,
    plotPreviewId: ItemId?,
    lassoPreviewKey: Int
): Int {
    var result = spec.hashCode()
    result = 31 * result + background.hashCode()
    result = 31 * result + showMeasurements.hashCode()
    result = 31 * result + geometryPreviewId.hashCode()
    result = 31 * result + mathPreviewId.hashCode()
    result = 31 * result + imagePreviewId.hashCode()
    result = 31 * result + plotPreviewId.hashCode()
    result = 31 * result + lassoPreviewKey
    result = 31 * result + plots.hashCode()
    result = 31 * result + shapes.hashCode()
    result = 31 * result + mathBlocks.hashCode()
    result = 31 * result + images.size
    images.forEach { image ->
        result = 31 * result + image.id.hashCode()
        result = 31 * result + image.z
        result = 31 * result + image.x.hashCode()
        result = 31 * result + image.y.hashCode()
        result = 31 * result + image.width.hashCode()
        result = 31 * result + image.height.hashCode()
        result = 31 * result + image.rotationDegrees.hashCode()
    }
    return result
}

@Suppress("ReturnCount")
private fun matrixFor(
    index: Int,
    selected: Set<Int>,
    coordinateMatrix: android.graphics.Matrix,
    pageScale: Float,
    dragOffset: Offset,
    rotationDegrees: Float,
    scale: Float,
    rotationCenterX: Float?,
    rotationCenterY: Float?
): android.graphics.Matrix {
    if (index !in selected) return coordinateMatrix
    if (dragOffset == Offset.Zero && rotationDegrees == 0f && scale == 1f) return coordinateMatrix
    return android.graphics.Matrix(coordinateMatrix).apply {
        if (scale != 1f && rotationCenterX != null && rotationCenterY != null) {
            postScale(scale, scale, rotationCenterX * pageScale, rotationCenterY * pageScale)
        }
        if (rotationDegrees != 0f && rotationCenterX != null && rotationCenterY != null) {
            postRotate(
                rotationDegrees,
                rotationCenterX * pageScale,
                rotationCenterY * pageScale
            )
        }
        if (dragOffset != Offset.Zero) {
            postTranslate(dragOffset.x * pageScale, dragOffset.y * pageScale)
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
