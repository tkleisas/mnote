@file:Suppress(
    "MagicNumber",
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
    "TooManyFunctions"
)

package dev.mnote.app.ui.editor.geometry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.mnote.app.R
import dev.mnote.app.geometry.GeometryRenderer
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.isDragGeometryTool
import dev.mnote.app.ui.editor.isGeometryTool
import dev.mnote.app.ui.editor.isTapGeometryTool
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometrySnapOptions
import dev.mnote.core.model.GeometrySnapping
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.Page
import dev.mnote.core.model.ShapePoint

private enum class SelectionDrag { NONE, MOVE, RESIZE, ROTATE }

@Composable
internal fun GeometryLayer(
    page: Page,
    pageScale: Float,
    options: GeometryLayerOptions,
    interactive: Boolean = true,
    drawContent: Boolean = true,
    onPreviewIdChanged: (ItemId?) -> Unit = {},
    externalSelectedId: ItemId? = null,
    onExternalSelectionConsumed: () -> Unit = {},
    onGroupTap: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val toolConfig = options.toolConfig
    val snapEnabled = options.snapEnabled
    val fillShapes = options.fillShapes
    val showMeasurements = options.showMeasurements
    val showGuides = options.showGuides
    val actions = options.actions
    var draftKind by remember(page.id) { mutableStateOf<GeometryKind?>(null) }
    val draftPoints = remember(page.id) { mutableStateListOf<ShapePoint>() }
    var draftCursor by remember(page.id) { mutableStateOf<ShapePoint?>(null) }
    var selectedId by remember(page.id) { mutableStateOf<ItemId?>(null) }
    LaunchedEffect(externalSelectedId) {
        if (externalSelectedId != null) {
            selectedId = externalSelectedId
            onExternalSelectionConsumed()
        }
    }
    var dragPreview by remember(page.id) { mutableStateOf<GeometryShape?>(null) }
    var rotationPreviewDegrees by remember(page.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(dragPreview?.id) {
        onPreviewIdChanged(dragPreview?.id)
    }

    val snapOptions = remember(snapEnabled) {
        GeometrySnapOptions(
            snapToGrid = snapEnabled,
            snapToPoints = snapEnabled,
            snapToIntersections = snapEnabled,
            snapToAngles = snapEnabled
        )
    }
    val candidates = remember(page.shapes, snapOptions) {
        GeometrySnapping.candidatePoints(page.shapes, snapOptions)
    }

    LaunchedEffect(toolConfig.tool) {
        draftKind = null
        draftPoints.clear()
        draftCursor = null
        if (
            toolConfig.tool != DrawingTool.SELECT &&
            toolConfig.tool != DrawingTool.EDIT_POINTS
        ) {
            selectedId = null
        }
    }

    val layerDescription = stringResource(R.string.geometry_tools)
    val selected = page.shapes.firstOrNull { it.id == selectedId }
    val activeSelected = dragPreview ?: selected
    val style = remember(toolConfig) {
        GeometryStyle(
            strokeColorArgb = toolConfig.colorArgb,
            strokeWidthPt = toolConfig.sizePt
        )
    }

    fun clearDraft() {
        draftKind = null
        draftPoints.clear()
        draftCursor = null
    }

    fun createShape(kind: GeometryKind, points: List<ShapePoint>, text: String? = null): NewGeometryShape? =
        runCatching {
            NewGeometryShape(
                kind = kind,
                points = points,
                style = style.copy(
                    fillColorArgb = fillColor(kind, fillShapes, style.strokeColorArgb)
                ),
                text = text
            )
        }.getOrNull()

    fun commit(kind: GeometryKind, points: List<ShapePoint>) {
        createShape(kind, points)?.let(actions.onInsert)
        clearDraft()
    }

    fun snapFirst(raw: ShapePoint): ShapePoint = clampToPage(
        GeometrySnapping.snapPoint(raw, candidates, snapOptions),
        page
    )

    fun snapEnd(kind: GeometryKind, start: ShapePoint, raw: ShapePoint): ShapePoint {
        val point = when (kind) {
            GeometryKind.LINE,
            GeometryKind.ARROW,
            GeometryKind.RECTANGLE,
            GeometryKind.ELLIPSE,
            GeometryKind.CIRCLE -> GeometrySnapping.snapSegmentEnd(
                start,
                raw,
                candidates,
                snapOptions
            )

            else -> raw
        }
        return clampToPage(point, page)
    }

    fun handlePolygonTap(point: ShapePoint) {
        if (draftKind != GeometryKind.POLYGON) {
            draftKind = GeometryKind.POLYGON
            draftPoints.clear()
            draftPoints += point
            draftCursor = point
            return
        }
        if (
            draftPoints.size >= 3 &&
            GeometryMath.distance(point, draftPoints.first()) <= HIT_TOLERANCE_PX / pageScale
        ) {
            commit(GeometryKind.POLYGON, draftPoints.toList())
            return
        }
        if (
            draftPoints.isEmpty() ||
            GeometryMath.distance(point, draftPoints.last()) >= MIN_POLYGON_VERTEX_PT
        ) {
            draftPoints += point
        }
        draftCursor = point
    }

    fun handleAngleTap(point: ShapePoint) {
        if (draftKind != GeometryKind.ANGLE) {
            draftKind = GeometryKind.ANGLE
            draftPoints.clear()
            draftPoints += point
            draftCursor = point
            return
        }
        when (draftPoints.size) {
            1 -> {
                draftPoints += point
                draftCursor = point
            }

            2 -> {
                val vertex = draftPoints[0]
                val snapped = GeometrySnapping.snapAngleFromReference(
                    vertex,
                    draftPoints[1],
                    point,
                    snapOptions
                ) ?: point
                draftPoints += clampToPage(snapped, page)
                val points = draftPoints.toList()
                if (points[1] != points[2]) {
                    commit(GeometryKind.ANGLE, points)
                } else {
                    clearDraft()
                }
            }

            else -> clearDraft()
        }
    }

    fun handleArcTap(point: ShapePoint) {
        if (draftKind != GeometryKind.ARC) {
            draftKind = GeometryKind.ARC
            draftPoints.clear()
            draftPoints += point
            draftCursor = point
            return
        }
        when (draftPoints.size) {
            1 -> {
                if (GeometryMath.distance(draftPoints[0], point) >= MIN_DRAW_PT) {
                    draftPoints += point
                }
                draftCursor = point
            }

            2 -> {
                val center = draftPoints[0]
                val end = GeometrySnapping.snapArcEnd(
                    center,
                    draftPoints[1],
                    point,
                    snapOptions
                )
                val clamped = clampToPage(end, page)
                val points = listOf(center, draftPoints[1], clamped)
                if (points[1] != points[2]) {
                    commit(GeometryKind.ARC, points)
                } else {
                    clearDraft()
                }
            }

            else -> clearDraft()
        }
    }

    fun handleTap(raw: ShapePoint) {
        when (toolConfig.tool) {
            DrawingTool.POINT -> {
                val point = snapFirst(raw)
                commit(GeometryKind.POINT, listOf(point))
            }

            DrawingTool.LABEL -> {
                val existing = page.shapes.asReversed().firstOrNull {
                    it.kind == GeometryKind.LABEL &&
                        GeometryMath.distanceTo(raw, it) <= HIT_TOLERANCE_PX / pageScale
                }
                if (existing != null) {
                    actions.onEditLabel(existing)
                } else {
                    actions.onLabel(snapFirst(raw))
                }
                clearDraft()
            }

            DrawingTool.POLYGON -> handlePolygonTap(snapFirst(raw))

            DrawingTool.ANGLE -> handleAngleTap(snapFirst(raw))

            DrawingTool.ARC -> handleArcTap(snapFirst(raw))

            else -> Unit
        }
    }

    val gestureModifier = if (interactive && toolConfig.tool.isGeometryTool) {
        Modifier.pointerInput(
            page.id,
            toolConfig.tool,
            pageScale,
            snapOptions,
            fillShapes,
            page.shapes,
            page.groupIds
        ) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                when {
                    toolConfig.tool == DrawingTool.SELECT -> {
                        val pagePoint = down.position.toPagePoint(pageScale)
                        val current = page.shapes.firstOrNull { it.id == selectedId }
                        if (current != null && isDeleteHandle(current, pagePoint, pageScale)) {
                            actions.onDelete(current)
                            selectedId = null
                        } else if (
                            current != null &&
                            isDuplicateHandle(current, pagePoint, pageScale)
                        ) {
                            actions.onDuplicate(current)
                            selectedId = null
                        } else {
                            val rotateHandleHit = current != null &&
                                isRotateHandle(current, pagePoint, pageScale)
                            val hit = if (rotateHandleHit) {
                                current
                            } else {
                                hitTestShape(
                                    page = page,
                                    point = pagePoint,
                                    pageScale = pageScale,
                                    selectedId = selectedId
                                )
                            }
                            if (hit == null || hit.id in page.lockedIds) {
                                selectedId = null
                            } else if (page.groupIds[hit.id] != null) {
                                onGroupTap(page.groupIds.getValue(hit.id))
                            } else {
                                selectedId = hit.id
                                val mode = when {
                                    isRotateHandle(hit, pagePoint, pageScale) ->
                                        SelectionDrag.ROTATE

                                    isResizeHandle(hit, pagePoint, pageScale) ->
                                        SelectionDrag.RESIZE

                                    else -> SelectionDrag.MOVE
                                }
                                val center = GeometryMath.center(hit)
                                val startAngle = GeometryMath.segmentAngleDegrees(
                                    center,
                                    pagePoint
                                )
                                var dragged = false
                                drag(down.id) { change ->
                                    dragged = true
                                    val currentPoint = change.position.toPagePoint(pageScale)
                                    dragPreview = when (mode) {
                                        SelectionDrag.MOVE -> clampShapeToPage(
                                            GeometryMath.translated(
                                                hit,
                                                currentPoint.x - pagePoint.x,
                                                currentPoint.y - pagePoint.y
                                            ),
                                            page
                                        )

                                        SelectionDrag.RESIZE -> resizeShape(hit, currentPoint, page)

                                        SelectionDrag.ROTATE -> {
                                            val delta = signedAngleDelta(
                                                GeometryMath.segmentAngleDegrees(
                                                    center,
                                                    currentPoint
                                                ),
                                                startAngle
                                            )
                                            rotationPreviewDegrees = delta
                                            clampShapeToPage(
                                                GeometryMath.rotated(hit, center, delta),
                                                page
                                            )
                                        }

                                        SelectionDrag.NONE -> hit
                                    }
                                    change.consume()
                                }
                                if (dragged) {
                                    dragPreview?.let(actions.onUpdate)
                                }
                                dragPreview = null
                                rotationPreviewDegrees = 0f
                            }
                        }
                        down.consume()
                    }

                    toolConfig.tool == DrawingTool.EDIT_POINTS -> {
                        val pagePoint = down.position.toPagePoint(pageScale)
                        val current = page.shapes.firstOrNull { it.id == selectedId }
                        val rotateHandle = current != null &&
                            isRotateHandle(current, pagePoint, pageScale)
                        val vertexIndex = current?.let {
                            vertexIndexAt(it, pagePoint, pageScale)
                        } ?: -1
                        if (current != null && rotateHandle) {
                            val center = GeometryMath.center(current)
                            val startAngle = GeometryMath.segmentAngleDegrees(
                                center,
                                pagePoint
                            )
                            var preview: GeometryShape? = null
                            drag(down.id) { change ->
                                val delta = signedAngleDelta(
                                    GeometryMath.segmentAngleDegrees(
                                        center,
                                        change.position.toPagePoint(pageScale)
                                    ),
                                    startAngle
                                )
                                rotationPreviewDegrees = delta
                                preview = clampShapeToPage(
                                    GeometryMath.rotated(current, center, delta),
                                    page
                                )
                                dragPreview = preview
                                change.consume()
                            }
                            preview?.let(actions.onUpdate)
                            dragPreview = null
                            rotationPreviewDegrees = 0f
                        } else if (current != null && vertexIndex >= 0) {
                            var preview: GeometryShape? = null
                            drag(down.id) { change ->
                                val currentPoint = clampToPage(
                                    change.position.toPagePoint(pageScale),
                                    page
                                )
                                val points = current.points.toMutableList().also {
                                    it[vertexIndex] = currentPoint
                                }
                                preview = runCatching {
                                    current.copy(points = points)
                                }.getOrNull() ?: preview
                                dragPreview = preview
                                change.consume()
                            }
                            preview?.let(actions.onUpdate)
                            dragPreview = null
                        } else {
                            val hit = hitTestShape(
                                page = page,
                                point = pagePoint,
                                pageScale = pageScale,
                                selectedId = selectedId
                            )
                            selectedId = hit?.id
                        }
                        down.consume()
                    }

                    toolConfig.tool.isDragGeometryTool -> {
                        val kind = toolConfig.tool.toGeometryKind() ?: return@awaitEachGesture
                        val start = snapFirst(down.position.toPagePoint(pageScale))
                        draftKind = kind
                        draftPoints.clear()
                        draftPoints += start
                        draftCursor = start
                        var end = start
                        drag(down.id) { change ->
                            end = snapEnd(kind, start, change.position.toPagePoint(pageScale))
                            draftCursor = end
                            change.consume()
                        }
                        if (GeometryMath.distance(start, end) >= MIN_DRAW_PT) {
                            commit(kind, listOf(start, end))
                        } else {
                            clearDraft()
                        }
                        down.consume()
                    }

                    toolConfig.tool.isTapGeometryTool -> {
                        val start = down.position
                        val up = waitForUpOrCancellation()
                        if (
                            up != null &&
                            (up.position - start).getDistance() < viewConfiguration.touchSlop
                        ) {
                            handleTap(start.toPagePoint(pageScale))
                        }
                        down.consume()
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("geometry-layer")
            .semantics { contentDescription = layerDescription }
            .then(gestureModifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvas = drawContext.canvas.nativeCanvas
            if (showGuides) {
                drawGuides(
                    canvas = canvas,
                    page = page,
                    pageScale = pageScale,
                    draftKind = draftKind,
                    draftPoints = draftPoints
                )
            }
            if (drawContent) {
                page.shapes.forEach { shape ->
                    val display = if (shape.id == selectedId && dragPreview != null) {
                        dragPreview!!
                    } else {
                        shape
                    }
                    GeometryRenderer.draw(canvas, display, pageScale, showMeasurements)
                }
            } else {
                dragPreview?.let { preview ->
                    GeometryRenderer.draw(canvas, preview, pageScale, showMeasurements)
                }
            }
            draftKind?.let { kind ->
                GeometryRenderer.drawDraft(
                    canvas = canvas,
                    kind = kind,
                    points = draftPoints,
                    cursor = draftCursor,
                    style = style,
                    scale = pageScale
                )
            }
            if (
                interactive &&
                toolConfig.tool == DrawingTool.SELECT &&
                activeSelected != null
            ) {
                drawSelection(
                    canvas,
                    activeSelected,
                    pageScale,
                    rotationPreviewDegrees
                )
            }
            if (
                interactive &&
                toolConfig.tool == DrawingTool.EDIT_POINTS &&
                activeSelected != null
            ) {
                drawVertexHandles(
                    canvas,
                    activeSelected,
                    pageScale,
                    rotationPreviewDegrees
                )
            }
        }
    }
}
