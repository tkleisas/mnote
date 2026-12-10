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
import androidx.compose.ui.graphics.toArgb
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
import dev.mnote.core.model.MM_TO_PAGE_PT
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.Page
import dev.mnote.core.model.ShapePoint
import kotlin.math.max
import kotlin.math.min

private enum class SelectionDrag { NONE, MOVE, RESIZE, ROTATE }

private val FillableKinds = setOf(
    GeometryKind.RECTANGLE,
    GeometryKind.ELLIPSE,
    GeometryKind.CIRCLE,
    GeometryKind.POLYGON
)

private const val MIN_DRAW_PT = 2.5f
private const val MIN_POLYGON_VERTEX_PT = 4f
private const val HIT_TOLERANCE_PX = 14f
private const val HANDLE_RADIUS_PX = 11f
private const val DELETE_RADIUS_PX = 13f
private const val ROTATE_HANDLE_OFFSET_PX = 28f
private const val VERTEX_RADIUS_PX = 12f
private const val SELECTION_COLOR = 0xFF1565C0.toInt()

@Composable
internal fun GeometryLayer(
    page: Page,
    pageScale: Float,
    options: GeometryLayerOptions,
    interactive: Boolean = true,
    drawContent: Boolean = true,
    onPreviewIdChanged: (ItemId?) -> Unit = {},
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
            page.shapes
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
                            if (hit == null) {
                                selectedId = null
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

private fun Offset.toPagePoint(pageScale: Float): ShapePoint = ShapePoint(x / pageScale, y / pageScale)

private fun DrawingTool.toGeometryKind(): GeometryKind? = when (this) {
    DrawingTool.LINE -> GeometryKind.LINE
    DrawingTool.ARROW -> GeometryKind.ARROW
    DrawingTool.RECTANGLE -> GeometryKind.RECTANGLE
    DrawingTool.ELLIPSE -> GeometryKind.ELLIPSE
    DrawingTool.CIRCLE -> GeometryKind.CIRCLE
    DrawingTool.POLYGON -> GeometryKind.POLYGON
    DrawingTool.ARC -> GeometryKind.ARC
    DrawingTool.ANGLE -> GeometryKind.ANGLE
    DrawingTool.POINT -> GeometryKind.POINT
    DrawingTool.LABEL -> GeometryKind.LABEL
    else -> null
}

private fun fillColor(kind: GeometryKind, fillShapes: Boolean, strokeColorArgb: Int): Int? =
    if (fillShapes && kind in FillableKinds) {
        (strokeColorArgb and 0x00FFFFFF) or 0x22000000
    } else {
        null
    }

private fun clampToPage(point: ShapePoint, page: Page): ShapePoint = ShapePoint(
    point.x.coerceIn(0f, page.spec.widthPt),
    point.y.coerceIn(0f, page.spec.heightPt)
)

private fun clampShapeToPage(shape: GeometryShape, page: Page): GeometryShape {
    val bounds = GeometryMath.bounds(shape)
    val dx = when {
        bounds.left < 0f -> -bounds.left
        bounds.right > page.spec.widthPt -> page.spec.widthPt - bounds.right
        else -> 0f
    }
    val dy = when {
        bounds.top < 0f -> -bounds.top
        bounds.bottom > page.spec.heightPt -> page.spec.heightPt - bounds.bottom
        else -> 0f
    }
    return if (dx == 0f && dy == 0f) shape else GeometryMath.translated(shape, dx, dy)
}

private fun resizeShape(shape: GeometryShape, current: ShapePoint, page: Page): GeometryShape {
    val bounds = GeometryMath.bounds(shape)
    val factorX = if (bounds.width > 0f) {
        (current.x - bounds.left) / bounds.width
    } else {
        1f
    }
    val factorY = if (bounds.height > 0f) {
        (current.y - bounds.top) / bounds.height
    } else {
        1f
    }
    val maxFactorX = if (bounds.width > 0f) {
        (page.spec.widthPt - bounds.left) / bounds.width
    } else {
        Float.MAX_VALUE
    }
    val maxFactorY = if (bounds.height > 0f) {
        (page.spec.heightPt - bounds.top) / bounds.height
    } else {
        Float.MAX_VALUE
    }
    val factor = min(min(max(factorX, factorY), maxFactorX), maxFactorY)
        .coerceIn(0.05f, 20f)
    return GeometryMath.scaled(shape, ShapePoint(bounds.left, bounds.top), factor)
}

private fun hitTestShape(page: Page, point: ShapePoint, pageScale: Float, selectedId: ItemId?): GeometryShape? {
    val outlineHit = page.shapes.asReversed().firstOrNull {
        GeometryMath.distanceTo(point, it) <= HIT_TOLERANCE_PX / pageScale
    }
    val fillHit = page.shapes.asReversed().firstOrNull {
        it.style.fillColorArgb != null && GeometryMath.containsFill(point, it)
    }
    return outlineHit ?: fillHit ?: page.shapes.firstOrNull {
        it.id == selectedId &&
            GeometryMath.bounds(it).contains(point, HIT_TOLERANCE_PX / pageScale)
    }
}

private fun editableVertices(shape: GeometryShape): List<ShapePoint> {
    if (
        shape.kind == GeometryKind.RECTANGLE ||
        shape.kind == GeometryKind.ELLIPSE
    ) {
        if (shape.rotationDegrees != 0f) return emptyList()
    }
    return shape.points
}

private fun vertexIndexAt(shape: GeometryShape, point: ShapePoint, pageScale: Float): Int =
    editableVertices(shape).indexOfFirst {
        GeometryMath.distance(it, point) <= VERTEX_RADIUS_PX / pageScale
    }

private fun drawVertexHandles(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val vertices = editableVertices(shape)
    val radius = VERTEX_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.5f / pageScale
    }
    canvas.save()
    canvas.scale(pageScale, pageScale)
    vertices.forEach { vertex ->
        canvas.drawCircle(vertex.x, vertex.y, radius, fill)
        canvas.drawCircle(vertex.x, vertex.y, radius, outline)
    }
    drawRotationHandle(canvas, shape, pageScale, rotationDegrees)
    canvas.restore()
}

private data class SelectionHandles(
    val delete: ShapePoint,
    val duplicate: ShapePoint,
    val rotate: ShapePoint,
    val resize: ShapePoint
)

private fun selectionHandles(shape: GeometryShape, pageScale: Float): SelectionHandles {
    val bounds = GeometryMath.bounds(shape)
    val rotateOffset = ROTATE_HANDLE_OFFSET_PX / pageScale
    return SelectionHandles(
        delete = ShapePoint(bounds.right, bounds.top),
        duplicate = ShapePoint(bounds.left, bounds.top),
        rotate = ShapePoint(bounds.centerX, bounds.bottom + rotateOffset),
        resize = ShapePoint(bounds.right, bounds.bottom)
    )
}

private fun isDeleteHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).delete, point) <=
        DELETE_RADIUS_PX / pageScale

private fun isDuplicateHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).duplicate, point) <=
        HANDLE_RADIUS_PX / pageScale

private fun isRotateHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).rotate, point) <=
        HANDLE_RADIUS_PX / pageScale

private fun isResizeHandle(shape: GeometryShape, point: ShapePoint, pageScale: Float): Boolean =
    GeometryMath.distance(selectionHandles(shape, pageScale).resize, point) <=
        HANDLE_RADIUS_PX / pageScale

private fun signedAngleDelta(current: Float, start: Float): Float {
    var delta = current - start
    while (delta > 180f) delta -= 360f
    while (delta < -180f) delta += 360f
    return delta
}

private fun drawGuides(
    canvas: android.graphics.Canvas,
    page: Page,
    pageScale: Float,
    draftKind: GeometryKind?,
    draftPoints: List<ShapePoint>
) {
    canvas.save()
    canvas.scale(pageScale, pageScale)
    drawRuler(canvas, page, pageScale)
    if (draftKind == GeometryKind.ANGLE && draftPoints.isNotEmpty()) {
        drawProtractor(canvas, draftPoints[0], pageScale)
    }
    canvas.restore()
}

private fun drawRuler(canvas: android.graphics.Canvas, page: Page, pageScale: Float) {
    val band = 20f / pageScale
    val bandPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(210, 255, 255, 255)
        style = android.graphics.Paint.Style.FILL
    }
    val tick = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        strokeWidth = 0.8f / pageScale
    }
    val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        textSize = 7f / pageScale
    }
    canvas.drawRect(0f, 0f, page.spec.widthPt, band, bandPaint)
    var millimetres = 0
    var x = 0f
    while (x <= page.spec.widthPt) {
        val length = when {
            millimetres % 10 == 0 -> 9f / pageScale
            millimetres % 5 == 0 -> 6f / pageScale
            else -> 3f / pageScale
        }
        canvas.drawLine(x, 0f, x, length, tick)
        if (millimetres % 10 == 0) {
            canvas.drawText(
                (millimetres / 10).toString(),
                x + 1f / pageScale,
                band - 2f / pageScale,
                text
            )
        }
        x += MM_TO_PAGE_PT
        millimetres++
    }
    var y = 0f
    while (y <= page.spec.heightPt) {
        canvas.drawLine(0f, y, 4f / pageScale, y, tick)
        y += MM_TO_PAGE_PT
    }
}

private fun drawProtractor(canvas: android.graphics.Canvas, vertex: ShapePoint, pageScale: Float) {
    val radius = 46f / pageScale
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 0.8f / pageScale
    }
    canvas.drawCircle(vertex.x, vertex.y, radius, paint)
    var degrees = 0
    while (degrees < 360) {
        val radians = Math.toRadians(degrees.toDouble())
        val cosValue = kotlin.math.cos(radians).toFloat()
        val sinValue = kotlin.math.sin(radians).toFloat()
        val length = if (degrees % 45 == 0) 9f / pageScale else 5f / pageScale
        canvas.drawLine(
            vertex.x + (radius - length) * cosValue,
            vertex.y + (radius - length) * sinValue,
            vertex.x + radius * cosValue,
            vertex.y + radius * sinValue,
            paint
        )
        degrees += 15
    }
}

private fun drawSelection(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val bounds = GeometryMath.bounds(shape)
    val margin = HANDLE_RADIUS_PX / pageScale
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.4f / pageScale
        pathEffect = android.graphics.DashPathEffect(
            floatArrayOf(6f / pageScale, 4f / pageScale),
            0f
        )
    }
    canvas.save()
    canvas.scale(pageScale, pageScale)
    canvas.drawRect(
        bounds.left - margin,
        bounds.top - margin,
        bounds.right + margin,
        bounds.bottom + margin,
        paint
    )
    val handles = selectionHandles(shape, pageScale)
    val handleRadius = HANDLE_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(paint).apply {
        pathEffect = null
    }
    val icon = android.graphics.Paint(outline).apply {
        strokeWidth = 1.6f / pageScale
    }
    val crossSize = 4f / pageScale

    canvas.drawCircle(handles.delete.x, handles.delete.y, DELETE_RADIUS_PX / pageScale, fill)
    canvas.drawCircle(handles.delete.x, handles.delete.y, DELETE_RADIUS_PX / pageScale, outline)
    canvas.drawLine(
        handles.delete.x - crossSize,
        handles.delete.y - crossSize,
        handles.delete.x + crossSize,
        handles.delete.y + crossSize,
        icon
    )
    canvas.drawLine(
        handles.delete.x - crossSize,
        handles.delete.y + crossSize,
        handles.delete.x + crossSize,
        handles.delete.y - crossSize,
        icon
    )

    val duplicateSize = 4f / pageScale
    canvas.drawCircle(handles.duplicate.x, handles.duplicate.y, handleRadius, fill)
    canvas.drawCircle(handles.duplicate.x, handles.duplicate.y, handleRadius, outline)
    canvas.drawRect(
        handles.duplicate.x - duplicateSize,
        handles.duplicate.y - duplicateSize,
        handles.duplicate.x,
        handles.duplicate.y,
        icon
    )
    canvas.drawRect(
        handles.duplicate.x,
        handles.duplicate.y,
        handles.duplicate.x + duplicateSize,
        handles.duplicate.y + duplicateSize,
        icon
    )

    canvas.drawCircle(handles.resize.x, handles.resize.y, handleRadius, fill)
    canvas.drawCircle(handles.resize.x, handles.resize.y, handleRadius, outline)
    drawRotationHandle(canvas, shape, pageScale, rotationDegrees)
    canvas.restore()
}

private fun drawRotationHandle(
    canvas: android.graphics.Canvas,
    shape: GeometryShape,
    pageScale: Float,
    rotationDegrees: Float
) {
    val handle = selectionHandles(shape, pageScale).rotate
    val radius = HANDLE_RADIUS_PX / pageScale
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.White.toArgb()
        style = android.graphics.Paint.Style.FILL
    }
    val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = SELECTION_COLOR
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1.5f / pageScale
    }
    canvas.drawCircle(handle.x, handle.y, radius, fill)
    canvas.drawCircle(handle.x, handle.y, radius, outline)
    val arrowRadius = 4f / pageScale
    canvas.drawArc(
        android.graphics.RectF(
            handle.x - arrowRadius,
            handle.y - arrowRadius,
            handle.x + arrowRadius,
            handle.y + arrowRadius
        ),
        40f,
        270f,
        false,
        outline
    )
    if (rotationDegrees != 0f) {
        val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = SELECTION_COLOR
            textSize = 8f / pageScale
            textAlign = android.graphics.Paint.Align.CENTER
        }
        canvas.drawText(
            String.format(java.util.Locale.getDefault(), "%.0f°", rotationDegrees),
            handle.x,
            handle.y + 16f / pageScale,
            label
        )
    }
}
