@file:Suppress(
    "ComplexCondition",
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "ReturnCount",
    "TooManyFunctions"
)

package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.strokes.Stroke as InkStroke
import dev.mnote.app.R
import dev.mnote.app.geometry.GeometryRenderer
import dev.mnote.app.math.MathBlockRenderer
import dev.mnote.app.plot.PlotRenderer
import dev.mnote.app.render.ImageBlockRenderer
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.Point
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MIN_LASSO_POINTS = 3
private const val DASH_ON = 12f
private const val DASH_OFF = 8f
private const val ROTATION_HANDLE_MARGIN_DP = 28f
private const val ROTATION_HANDLE_RADIUS_DP = 8f
private const val ROTATION_HANDLE_HIT_RADIUS_DP = 22f
private const val MIN_GROUP_SCALE = 0.05f
private const val MAX_GROUP_SCALE = 20f

@Suppress("LongMethod")
@Composable
internal fun LassoOverlay(
    pageScale: Float,
    strokes: SnapshotStateList<InkStroke>,
    selectableCount: Int,
    state: LassoState,
    actions: LassoActions,
    mathBlocks: List<MathBlock> = emptyList(),
    images: List<ImageBlock> = emptyList(),
    shapes: List<GeometryShape> = emptyList(),
    plots: List<PlotBlock> = emptyList(),
    inkIds: List<ItemId> = emptyList(),
    groupIds: Map<ItemId, String> = emptyMap(),
    lockedIds: Set<ItemId> = emptySet(),
    hiddenIds: Set<ItemId> = emptySet(),
    opacities: Map<ItemId, Float> = emptyMap(),
    showMeasurements: Boolean = true,
    allowLasso: Boolean = true,
    allowSelectionTap: Boolean = false,
    modifier: Modifier = Modifier
) {
    var lassoPath by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val accent = MaterialTheme.colorScheme.primary
    var showOpacityDialog by remember { mutableStateOf(false) }
    var opacityDraft by remember { mutableStateOf(1f) }
    val selectedIds = state.selection?.let { selectionObjectIds(it, inkIds) }.orEmpty()
    val allLocked = selectedIds.isNotEmpty() && selectedIds.all { it in lockedIds }
    val selectedOpacity = selectedIds.minOfOrNull { opacities[it] ?: 1f } ?: 1f
    val density = LocalDensity.current
    val rotationMarginPage = with(density) {
        ROTATION_HANDLE_MARGIN_DP.dp.toPx() / pageScale
    }
    val rotationHitRadiusPage = with(density) {
        ROTATION_HANDLE_HIT_RADIUS_DP.dp.toPx() / pageScale
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .lassoGestures(
                    pageScale = pageScale,
                    strokes = strokes,
                    selectableCount = selectableCount,
                    mathBlocks = mathBlocks,
                    images = images,
                    shapes = shapes,
                    plots = plots,
                    inkIds = inkIds,
                    groupIds = groupIds,
                    hiddenIds = hiddenIds,
                    selection = state.selection,
                    rotationMarginPage = rotationMarginPage,
                    rotationHitRadiusPage = rotationHitRadiusPage,
                    allowLasso = allowLasso,
                    allowSelectionTap = allowSelectionTap,
                    actions = actions,
                    onPath = { lassoPath = it }
                )
        ) {
            drawLassoInteraction(
                accent = accent,
                lassoPath = lassoPath,
                state = state,
                pageScale = pageScale,
                selectedStrokes = state.selection
                    ?.indices
                    ?.mapNotNull { strokes.getOrNull(it) }
                    .orEmpty(),
                selectedMath = state.selection
                    ?.mathIds
                    ?.mapNotNull { id -> mathBlocks.firstOrNull { it.id == id } }
                    .orEmpty(),
                selectedImages = state.selection
                    ?.imageIds
                    ?.mapNotNull { id -> images.firstOrNull { it.id == id } }
                    .orEmpty(),
                selectedShapes = state.selection
                    ?.shapeIds
                    ?.mapNotNull { id -> shapes.firstOrNull { it.id == id } }
                    .orEmpty(),
                selectedPlots = state.selection
                    ?.plotIds
                    ?.mapNotNull { id -> plots.firstOrNull { it.id == id } }
                    .orEmpty(),
                rotationDegrees = state.rotationDegrees,
                scale = state.scale,
                showMeasurements = showMeasurements
            )
        }

        state.selection?.let { selection ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if (!selection.hasNonInkObjects) {
                        if (selection.indices.size == 1) {
                            TextButton(
                                onClick = {
                                    selection.indices.firstOrNull()?.let(actions.onRecognize)
                                }
                            ) {
                                Text(stringResource(R.string.recognize_selection))
                            }
                        }
                        TextButton(
                            onClick = { actions.onRecognizeFormula(selection.indices) },
                            modifier = Modifier.testTag("lasso-recognize-formula")
                        ) {
                            Text(stringResource(R.string.formula_assist_lasso_action))
                        }
                    }
                    val selectedGroupIds = selectedIds
                        .mapNotNull { groupIds[it] }
                        .toSet()
                    val canUngroup = selectedIds.isNotEmpty() &&
                        selectedIds.all { groupIds[it] != null } &&
                        selectedGroupIds.size == 1 &&
                        groupIds.count { it.value in selectedGroupIds } == selectedIds.size
                    if (canUngroup) {
                        TextButton(
                            onClick = { actions.onUngroup(selection) },
                            modifier = Modifier.testTag("lasso-ungroup")
                        ) {
                            Text(stringResource(R.string.ungroup_selection))
                        }
                    } else if (selectedIds.size >= 2) {
                        TextButton(
                            onClick = { actions.onGroup(selection) },
                            modifier = Modifier.testTag("lasso-group")
                        ) {
                            Text(stringResource(R.string.group_selection))
                        }
                    }
                    TextButton(
                        onClick = { actions.onDuplicateSelection(selection) },
                        modifier = Modifier.testTag("lasso-duplicate")
                    ) {
                        Text(stringResource(R.string.duplicate_selection))
                    }
                    TextButton(
                        onClick = { actions.onSetLocked(selection, !allLocked) },
                        modifier = Modifier.testTag("lasso-lock")
                    ) {
                        Text(
                            stringResource(
                                if (allLocked) R.string.unlock_selection else R.string.lock_selection
                            )
                        )
                    }
                    TextButton(
                        onClick = { actions.onHide(selection) },
                        modifier = Modifier.testTag("lasso-hide")
                    ) {
                        Text(stringResource(R.string.hide_selection))
                    }
                    TextButton(
                        onClick = {
                            opacityDraft = selectedOpacity
                            showOpacityDialog = true
                        },
                        modifier = Modifier.testTag("lasso-opacity")
                    ) {
                        Text(stringResource(R.string.opacity_selection))
                    }
                    TextButton(
                        onClick = { actions.onDelete(selection) },
                        modifier = Modifier.testTag("lasso-delete-selection")
                    ) {
                        Text(stringResource(R.string.delete_selection))
                    }
                }
            }
        }
        if (showOpacityDialog && state.selection != null) {
            AlertDialog(
                onDismissRequest = { showOpacityDialog = false },
                title = { Text(stringResource(R.string.opacity_dialog_title)) },
                text = {
                    Column {
                        Text("${(opacityDraft * 100f).roundToInt()}%")
                        Slider(
                            value = opacityDraft,
                            onValueChange = { opacityDraft = it },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("lasso-opacity-slider")
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            state.selection?.let { actions.onSetOpacity(it, opacityDraft) }
                            showOpacityDialog = false
                        },
                        modifier = Modifier.testTag("lasso-opacity-apply")
                    ) {
                        Text(stringResource(R.string.plot_apply_style))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showOpacityDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

private fun Modifier.lassoGestures(
    pageScale: Float,
    strokes: SnapshotStateList<InkStroke>,
    selectableCount: Int,
    mathBlocks: List<MathBlock>,
    images: List<ImageBlock>,
    shapes: List<GeometryShape>,
    plots: List<PlotBlock>,
    inkIds: List<ItemId>,
    groupIds: Map<ItemId, String>,
    hiddenIds: Set<ItemId>,
    selection: LassoSelection?,
    rotationMarginPage: Float,
    rotationHitRadiusPage: Float,
    allowLasso: Boolean,
    allowSelectionTap: Boolean,
    actions: LassoActions,
    onPath: (List<Offset>) -> Unit
): Modifier = pointerInput(
    pageScale,
    selection,
    selectableCount,
    mathBlocks,
    images,
    shapes,
    plots,
    inkIds,
    groupIds,
    hiddenIds,
    allowLasso,
    allowSelectionTap
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val active = selection
        val downPage = Point(
            x = down.position.x / pageScale,
            y = down.position.y / pageScale
        )
        if (active != null && !active.isEmpty) {
            val center = Point(active.bounds.centerX, active.bounds.centerY)
            val handle = rotationHandlePoint(active.bounds, rotationMarginPage)
            if (distance(downPage, handle) <= rotationHitRadiusPage) {
                var previousAngle = angleDegrees(center, downPage)
                var rotation = 0f
                drag(down.id) { change ->
                    val point = Point(
                        x = change.position.x / pageScale,
                        y = change.position.y / pageScale
                    )
                    val angle = angleDegrees(center, point)
                    rotation = normalizeDegrees(
                        rotation + shortestAngleDegrees(angle - previousAngle)
                    )
                    previousAngle = angle
                    actions.onRotationChange(rotation)
                    change.consume()
                }
                if (rotation != 0f) {
                    actions.onTransform(active, 0f, 0f, rotation)
                } else {
                    actions.onRotationChange(0f)
                }
                down.consume()
                return@awaitEachGesture
            }
        }
        if (active != null && !active.isEmpty) {
            val center = Point(active.bounds.centerX, active.bounds.centerY)
            val resizeHandle = Point(active.bounds.right, active.bounds.bottom)
            if (distance(downPage, resizeHandle) <= rotationHitRadiusPage) {
                val startDistance = kotlin.math.hypot(
                    downPage.x - center.x,
                    downPage.y - center.y
                ).coerceAtLeast(0.001f)
                var scaleValue = 1f
                drag(down.id) { change ->
                    val point = Point(
                        x = change.position.x / pageScale,
                        y = change.position.y / pageScale
                    )
                    val currentDistance = kotlin.math.hypot(
                        point.x - center.x,
                        point.y - center.y
                    )
                    scaleValue = (currentDistance / startDistance)
                        .coerceIn(MIN_GROUP_SCALE, MAX_GROUP_SCALE)
                    actions.onScaleChange(scaleValue)
                    change.consume()
                }
                if (scaleValue != 1f) {
                    actions.onScale(active, scaleValue)
                } else {
                    actions.onScaleChange(1f)
                }
                down.consume()
                return@awaitEachGesture
            }
        }
        if (active != null && active.bounds.contains(downPage)) {
            var offset = Offset.Zero
            drag(down.id) { change ->
                val delta = change.positionChange()
                offset += Offset(x = delta.x / pageScale, y = delta.y / pageScale)
                actions.onDragOffsetChange(offset)
                change.consume()
            }
            if (offset != Offset.Zero) {
                actions.onTransform(active, offset.x, offset.y, 0f)
            } else if (allowSelectionTap) {
                hitTestMember(
                    point = downPage,
                    strokes = strokes,
                    inkIds = inkIds,
                    mathBlocks = mathBlocks,
                    images = images,
                    shapes = shapes,
                    plots = plots,
                    hiddenIds = hiddenIds
                )?.let(actions.onDrillIn)
            }
            actions.onDragOffsetChange(Offset.Zero)
            down.consume()
            return@awaitEachGesture
        }
        if (!allowLasso) {
            actions.onClearSelection()
            down.consume()
            return@awaitEachGesture
        }

        val screenPoints = mutableListOf(down.position)
        onPath(screenPoints.toList())
        drag(down.id) { change ->
            screenPoints += change.position
            onPath(screenPoints.toList())
            change.consume()
        }
        val polygon = screenPoints.map { point ->
            Point(x = point.x / pageScale, y = point.y / pageScale)
        }
        val directInkIndices = if (polygon.size >= MIN_LASSO_POINTS) {
            (0 until minOf(strokes.size, selectableCount))
                .filter { index ->
                    inkIds.getOrNull(index) !in hiddenIds &&
                        LassoGeometry.polylineSelected(strokes[index].pagePoints(), polygon)
                }
                .toSet()
        } else {
            emptySet()
        }
        val directMath = if (polygon.size >= MIN_LASSO_POINTS) {
            mathBlocks.filter { block ->
                block.id !in hiddenIds &&
                    block.selectionPoints().any { LassoGeometry.contains(polygon, it) }
            }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val directImages = if (polygon.size >= MIN_LASSO_POINTS) {
            images.filter { image ->
                image.id !in hiddenIds &&
                    image.selectionPoints().any { LassoGeometry.contains(polygon, it) }
            }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val directShapes = if (polygon.size >= MIN_LASSO_POINTS) {
            shapes.filter { shape ->
                shape.id !in hiddenIds &&
                    shape.selectionPoints().any { LassoGeometry.contains(polygon, it) }
            }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val directPlots = if (polygon.size >= MIN_LASSO_POINTS) {
            plots.filter { plot ->
                plot.id !in hiddenIds &&
                    plot.selectionPoints().any { LassoGeometry.contains(polygon, it) }
            }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val directIds = buildSet {
            directInkIndices.mapNotNullTo(this) { inkIds.getOrNull(it) }
            addAll(directMath)
            addAll(directImages)
            addAll(directShapes)
            addAll(directPlots)
        }
        val touchedGroups = directIds.mapNotNull { groupIds[it] }.toSet()
        val expandedIds = if (touchedGroups.isEmpty()) {
            directIds
        } else {
            directIds + (groupIds.filterValues { it in touchedGroups }.keys - hiddenIds)
        }
        val selected = directInkIndices + inkIds.withIndex()
            .filter { (_, id) -> id in expandedIds }
            .map { it.index }
        val selectedMath = directMath + mathBlocks.filter {
            it.id in expandedIds
        }.map { it.id }
        val selectedImages = directImages + images.filter {
            it.id in expandedIds
        }.map { it.id }
        val selectedShapes = directShapes + shapes.filter {
            it.id in expandedIds
        }.map { it.id }
        val selectedPlots = directPlots + plots.filter {
            it.id in expandedIds
        }.map { it.id }
        val selectedPoints = buildList {
            selected.forEach { addAll(strokes[it].pagePoints()) }
            selectedMath.forEach { id ->
                mathBlocks.firstOrNull { it.id == id }?.let { addAll(it.selectionPoints()) }
            }
            selectedImages.forEach { id ->
                images.firstOrNull { it.id == id }?.let { addAll(it.selectionPoints()) }
            }
            selectedShapes.forEach { id ->
                shapes.firstOrNull { it.id == id }?.let { addAll(it.selectionPoints()) }
            }
            selectedPlots.forEach { id ->
                plots.firstOrNull { it.id == id }?.let { addAll(it.selectionPoints()) }
            }
        }
        val bounds = LassoGeometry.bounds(selectedPoints)
        actions.onSelectionChange(
            if ((
                    selected.isEmpty() && selectedMath.isEmpty() &&
                        selectedImages.isEmpty() && selectedShapes.isEmpty() &&
                        selectedPlots.isEmpty()
                    ) ||
                bounds == null
            ) {
                null
            } else {
                LassoSelection(
                    indices = selected,
                    bounds = bounds,
                    mathIds = selectedMath,
                    imageIds = selectedImages,
                    shapeIds = selectedShapes,
                    plotIds = selectedPlots
                )
            }
        )
        onPath(emptyList())
        down.consume()
    }
}

private fun DrawScope.drawLassoInteraction(
    accent: Color,
    lassoPath: List<Offset>,
    state: LassoState,
    pageScale: Float,
    selectedStrokes: List<InkStroke>,
    selectedMath: List<MathBlock>,
    selectedImages: List<ImageBlock>,
    selectedShapes: List<GeometryShape>,
    selectedPlots: List<PlotBlock>,
    rotationDegrees: Float,
    scale: Float,
    showMeasurements: Boolean
) {
    if (lassoPath.size > 1) {
        val path = Path().apply {
            moveTo(lassoPath.first().x, lassoPath.first().y)
            lassoPath.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
        drawPath(path, accent.copy(alpha = 0.12f))
        drawPath(path, accent, style = Stroke(width = 2.dp.toPx()))
    }
    state.selection?.let { active ->
        drawSelection(
            accent = accent,
            selection = active,
            dragOffset = state.dragOffset,
            pageScale = pageScale,
            selectedStrokes = selectedStrokes,
            selectedMath = selectedMath,
            selectedImages = selectedImages,
            selectedShapes = selectedShapes,
            selectedPlots = selectedPlots,
            rotationDegrees = rotationDegrees,
            scale = scale,
            showMeasurements = showMeasurements
        )
    }
}

private fun DrawScope.drawSelection(
    accent: Color,
    selection: LassoSelection,
    dragOffset: Offset,
    pageScale: Float,
    selectedStrokes: List<InkStroke>,
    selectedMath: List<MathBlock>,
    selectedImages: List<ImageBlock>,
    selectedShapes: List<GeometryShape>,
    selectedPlots: List<PlotBlock>,
    rotationDegrees: Float,
    scale: Float,
    showMeasurements: Boolean
) {
    val offsetX = dragOffset.x * pageScale
    val offsetY = dragOffset.y * pageScale
    val center = Offset(
        x = selection.bounds.centerX * pageScale + offsetX,
        y = selection.bounds.centerY * pageScale + offsetY
    )
    val baseWidth = (selection.bounds.right - selection.bounds.left) * pageScale
    val baseHeight = (selection.bounds.bottom - selection.bounds.top) * pageScale
    val width = baseWidth * scale
    val height = baseHeight * scale
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    if (dragOffset != Offset.Zero || rotationDegrees != 0f || scale != 1f) {
        drawObjectPreview(
            center = center,
            dragOffset = dragOffset,
            rotationDegrees = rotationDegrees,
            scale = scale,
            pageScale = pageScale,
            mathBlocks = selectedMath,
            images = selectedImages,
            shapes = selectedShapes,
            plots = selectedPlots,
            showMeasurements = showMeasurements
        )
    }
    rotate(rotationDegrees, center) {
        drawRect(
            color = accent.copy(alpha = 0.06f),
            topLeft = Offset(left, top),
            size = Size(width, height)
        )
        scale(scale, scale, center) {
            selectedStrokes.forEach { stroke ->
                drawSelectedStroke(stroke, accent, offsetX, offsetY, pageScale)
            }
        }
        drawRect(
            color = accent,
            topLeft = Offset(left, top),
            size = Size(width, height),
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(DASH_ON, DASH_OFF)
                )
            )
        )
        drawSelectionHandles(accent, left, top, width, height)
        if (!selection.isEmpty) {
            drawRotationHandle(accent, left, top, width)
            drawResizeHandle(accent, Offset(left + width, top + height))
        }
    }
}

private fun DrawScope.drawSelectedStroke(
    stroke: InkStroke,
    accent: Color,
    offsetX: Float,
    offsetY: Float,
    pageScale: Float
) {
    val points = stroke.pagePoints()
    if (points.size <= 1) return
    val path = Path().apply {
        moveTo(points.first().x * pageScale + offsetX, points.first().y * pageScale + offsetY)
        points.drop(1).forEach { point ->
            lineTo(point.x * pageScale + offsetX, point.y * pageScale + offsetY)
        }
    }
    drawPath(
        path = path,
        color = accent.copy(alpha = 0.28f),
        style = Stroke(
            width = stroke.brush.size * pageScale + 8.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun DrawScope.drawRotationHandle(accent: Color, left: Float, top: Float, width: Float) {
    val lineWidth = 2.dp.toPx()
    val topCenter = Offset(left + width / 2f, top)
    val center = Offset(topCenter.x, top - ROTATION_HANDLE_MARGIN_DP.dp.toPx())
    drawLine(
        color = accent,
        start = topCenter,
        end = center,
        strokeWidth = lineWidth
    )
    val radius = ROTATION_HANDLE_RADIUS_DP.dp.toPx()
    drawCircle(color = Color.White, radius = radius, center = center)
    drawCircle(
        color = accent,
        radius = radius,
        center = center,
        style = Stroke(width = lineWidth)
    )
    val arcRadius = radius * 0.55f
    drawArc(
        color = accent,
        startAngle = 40f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
        size = Size(arcRadius * 2f, arcRadius * 2f),
        style = Stroke(width = lineWidth)
    )
}

private fun DrawScope.drawResizeHandle(accent: Color, center: Offset) {
    val radius = 7.dp.toPx()
    drawCircle(color = accent, radius = radius, center = center)
    drawCircle(color = Color.White, radius = radius * 0.45f, center = center)
}

private fun DrawScope.drawSelectionHandles(accent: Color, left: Float, top: Float, width: Float, height: Float) {
    val handleRadius = 5.dp.toPx()
    listOf(
        Offset(left, top),
        Offset(left + width, top),
        Offset(left, top + height),
        Offset(left + width, top + height)
    ).forEach { center ->
        drawCircle(color = Color.White, radius = handleRadius, center = center)
        drawCircle(
            color = accent,
            radius = handleRadius,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

private fun DrawScope.drawObjectPreview(
    center: Offset,
    dragOffset: Offset,
    rotationDegrees: Float,
    scale: Float,
    pageScale: Float,
    mathBlocks: List<MathBlock>,
    images: List<ImageBlock>,
    shapes: List<GeometryShape>,
    plots: List<PlotBlock>,
    showMeasurements: Boolean
) {
    if (mathBlocks.isEmpty() && images.isEmpty() && shapes.isEmpty() && plots.isEmpty()) return
    val canvas = drawContext.canvas.nativeCanvas
    canvas.save()
    canvas.translate(dragOffset.x * pageScale, dragOffset.y * pageScale)
    canvas.translate(center.x, center.y)
    canvas.rotate(rotationDegrees)
    canvas.scale(scale, scale)
    canvas.translate(-center.x, -center.y)
    images.forEach { image ->
        ImageBlockRenderer.draw(canvas, listOf(image), pageScale)
    }
    mathBlocks.forEach { block ->
        MathBlockRenderer.draw(canvas, block, pageScale)
    }
    shapes.forEach { shape ->
        GeometryRenderer.draw(canvas, shape, pageScale, showMeasurements)
    }
    plots.forEach { plot ->
        PlotRenderer.draw(canvas, plot, pageScale)
    }
    canvas.restore()
}

private fun MathBlock.selectionPoints(): List<Point> = rotatedRectanglePoints(x, y, width, height, rotationDegrees)

private fun ImageBlock.selectionPoints(): List<Point> = rotatedRectanglePoints(x, y, width, height, rotationDegrees)

private fun PlotBlock.selectionPoints(): List<Point> = rotatedRectanglePoints(x, y, width, height, rotationDegrees)

private fun GeometryShape.selectionPoints(): List<Point> {
    val bounds = GeometryMath.bounds(this)
    return rotatedRectanglePoints(
        bounds.left,
        bounds.top,
        bounds.right - bounds.left,
        bounds.bottom - bounds.top,
        rotationDegrees
    )
}

private fun hitTestMember(
    point: Point,
    strokes: List<InkStroke>,
    inkIds: List<ItemId>,
    mathBlocks: List<MathBlock>,
    images: List<ImageBlock>,
    shapes: List<GeometryShape>,
    plots: List<PlotBlock>,
    hiddenIds: Set<ItemId>
): ItemId? {
    mathBlocks.firstOrNull { block ->
        block.id !in hiddenIds &&
            rotatedRectangleContains(point, block.x, block.y, block.width, block.height, block.rotationDegrees)
    }?.let { return it.id }
    plots.firstOrNull { plot ->
        plot.id !in hiddenIds &&
            rotatedRectangleContains(point, plot.x, plot.y, plot.width, plot.height, plot.rotationDegrees)
    }?.let { return it.id }
    images.firstOrNull { image ->
        image.id !in hiddenIds &&
            rotatedRectangleContains(point, image.x, image.y, image.width, image.height, image.rotationDegrees)
    }?.let { return it.id }
    shapes.firstOrNull { shape ->
        shape.id !in hiddenIds && (
            shape.selectionPoints().any { candidate ->
                kotlin.math.abs(candidate.x - point.x) < 1e-3f &&
                    kotlin.math.abs(candidate.y - point.y) < 1e-3f
            } || LassoGeometry.contains(shape.selectionPoints(), point)
            )
    }?.let { return it.id }
    strokes.forEachIndexed { index, stroke ->
        if (inkIds.getOrNull(index) !in hiddenIds && stroke.pagePoints().any { candidate ->
                kotlin.math.hypot(candidate.x - point.x, candidate.y - point.y) <= 14f
            }
        ) {
            return inkIds.getOrNull(index)
        }
    }
    return null
}

private fun rotatedRectangleContains(
    point: Point,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    rotationDegrees: Float
): Boolean {
    val centerX = x + width / 2f
    val centerY = y + height / 2f
    val radians = Math.toRadians(-rotationDegrees.toDouble())
    val cos = kotlin.math.cos(radians).toFloat()
    val sin = kotlin.math.sin(radians).toFloat()
    val dx = point.x - centerX
    val dy = point.y - centerY
    val localX = dx * cos - dy * sin
    val localY = dx * sin + dy * cos
    return kotlin.math.abs(localX) <= width / 2f && kotlin.math.abs(localY) <= height / 2f
}

private fun selectionObjectIds(selection: LassoSelection, inkIds: List<ItemId>): Set<ItemId> = buildSet {
    selection.indices.mapNotNullTo(this) { inkIds.getOrNull(it) }
    addAll(selection.mathIds)
    addAll(selection.imageIds)
    addAll(selection.shapeIds)
}

private fun rotationHandlePoint(bounds: PageBounds, margin: Float): Point =
    Point(x = bounds.centerX, y = bounds.top - margin)

private fun distance(first: Point, second: Point): Float = hypot(first.x - second.x, first.y - second.y)

private fun angleDegrees(center: Point, point: Point): Float = Math.toDegrees(
    atan2(point.y - center.y, point.x - center.x).toDouble()
).toFloat()

private fun normalizeDegrees(degrees: Float): Float {
    var value = degrees % 360f
    if (value < 0f) value += 360f
    return value
}

private fun shortestAngleDegrees(degrees: Float): Float {
    var value = degrees % 360f
    if (value > 180f) value -= 360f
    if (value < -180f) value += 360f
    return value
}
