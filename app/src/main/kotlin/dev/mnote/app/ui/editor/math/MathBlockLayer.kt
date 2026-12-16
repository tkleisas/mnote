@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MagicNumber"
)

package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.math.MathBlockRenderer
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun MathBlockLayer(
    blocks: List<MathBlock>,
    pageScale: Float,
    actions: MathBlockActions,
    interactive: Boolean,
    interaction: MathBlockInteraction = MathBlockInteraction.EDIT,
    drawContent: Boolean = true,
    showDelete: Boolean = false,
    onPreviewIdChanged: (ItemId?) -> Unit = {},
    groupIds: Map<ItemId, String> = emptyMap(),
    onGroupTap: (String) -> Unit = {},
    externalSelectedId: ItemId? = null,
    onExternalSelectionConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedId by remember { mutableStateOf<ItemId?>(null) }
    LaunchedEffect(externalSelectedId) {
        if (externalSelectedId != null) {
            selectedId = externalSelectedId
            onExternalSelectionConsumed()
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        blocks.forEach { block ->
            MathBlockBox(
                block = block,
                pageScale = pageScale,
                actions = actions,
                interactive = interactive,
                interaction = interaction,
                drawContent = drawContent,
                showDelete = showDelete,
                selected = block.id == selectedId,
                groupId = groupIds[block.id],
                onSelect = { selectedId = block.id },
                onGroupTap = onGroupTap,
                onPreviewIdChanged = onPreviewIdChanged
            )
        }
    }
}

private const val MIN_BLOCK_WIDTH_PT = 24f
private const val FULL_ROTATION_DEGREES = 360f
private const val ROTATION_SNAP_DEGREES = 4f

private data class SelectionFrame(
    val center: Offset,
    val halfWidth: Float,
    val halfHeight: Float,
    val rotationDegrees: Float
) {
    fun point(localX: Float, localY: Float): Offset {
        val radians = rotationDegrees * PI / 180.0
        val cos = cos(radians).toFloat()
        val sin = sin(radians).toFloat()
        return Offset(
            x = center.x + localX * cos - localY * sin,
            y = center.y + localX * sin + localY * cos
        )
    }
}

@Composable
private fun MathBlockBox(
    block: MathBlock,
    pageScale: Float,
    actions: MathBlockActions,
    interactive: Boolean,
    interaction: MathBlockInteraction,
    drawContent: Boolean,
    showDelete: Boolean,
    selected: Boolean,
    groupId: String?,
    onSelect: () -> Unit,
    onGroupTap: (String) -> Unit,
    onPreviewIdChanged: (ItemId?) -> Unit
) {
    var dragOffset by remember(block.id) { mutableStateOf(Offset.Zero) }
    var resizePreview by remember(block.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    var rotationPreview by remember(block.id) { mutableStateOf<Float?>(null) }
    val displayRotation = rotationPreview ?: block.rotationDegrees
    val currentSelected by rememberUpdatedState(selected)
    val displayWidth = resizePreview?.first ?: block.width
    val displayHeight = resizePreview?.second ?: block.height
    val previewing = dragOffset != Offset.Zero || resizePreview != null || rotationPreview != null
    LaunchedEffect(previewing) {
        onPreviewIdChanged(if (previewing) block.id else null)
    }
    val deleteLabel = stringResource(R.string.math_delete)
    val resizeLabel = stringResource(R.string.math_resize)
    val rotateLabel = stringResource(R.string.math_rotate)
    val resetRotationLabel = stringResource(R.string.math_reset_rotation)
    val density = LocalDensity.current
    val width = with(density) { (displayWidth * pageScale).toDp() }
    val height = with(density) { (displayHeight * pageScale).toDp() }
    val handleRadius = with(density) { 8.dp.toPx() }
    val frameStroke = with(density) { 1.dp.toPx() }
    val rotateMargin = with(density) { 24.dp.toPx() }
    val touchHalf = with(density) { 20.dp.toPx() }
    val resetHalfWidth = with(density) { 32.dp.toPx() }
    val resetHalfHeight = with(density) { 14.dp.toPx() }

    val selectionFrame = SelectionFrame(
        center = Offset(
            x = (block.x + displayWidth / 2f) * pageScale + dragOffset.x,
            y = (block.y + displayHeight / 2f) * pageScale + dragOffset.y
        ),
        halfWidth = displayWidth * pageScale / 2f,
        halfHeight = displayHeight * pageScale / 2f,
        rotationDegrees = displayRotation
    )
    val interactionFrame = selectionFrame.copy(rotationDegrees = block.rotationDegrees)
    val rotateAnchor = interactionFrame.point(
        0f,
        -interactionFrame.halfHeight - rotateMargin
    )
    val resizeAnchor = selectionFrame.point(
        selectionFrame.halfWidth,
        selectionFrame.halfHeight
    )
    val resetAnchor = selectionFrame.point(
        0f,
        selectionFrame.halfHeight + rotateMargin
    )

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(block.id, pageScale, groupId) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var total = Offset.Zero
                drag(down.id) { change ->
                    total += change.positionChange()
                    dragOffset = total
                    change.consume()
                }
                if (total.getDistance() < viewConfiguration.touchSlop) {
                    if (interaction == MathBlockInteraction.EDIT) {
                        if (currentSelected) {
                            actions.onEdit(block)
                        } else if (groupId != null) {
                            onGroupTap(groupId)
                        } else {
                            onSelect()
                        }
                    }
                } else {
                    actions.onMove(
                        block.id,
                        block.x + total.x / pageScale,
                        block.y + total.y / pageScale
                    )
                }
                dragOffset = Offset.Zero
                down.consume()
            }
        }
    } else {
        Modifier
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (block.x * pageScale + dragOffset.x).roundToInt(),
                        y = (block.y * pageScale + dragOffset.y).roundToInt()
                    )
                }
                .size(width = width, height = height)
                .semantics { contentDescription = block.latex }
                .then(gestureModifier)
        ) {
            if (drawContent || previewing) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    MathBlockRenderer.draw(
                        canvas = drawContext.canvas.nativeCanvas,
                        block = block.copy(
                            x = 0f,
                            y = 0f,
                            width = displayWidth,
                            height = displayHeight,
                            rotationDegrees = displayRotation
                        ),
                        scale = pageScale
                    )
                }
            }
            if (showDelete) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .testTag("math-delete-${block.id.value}")
                        .clickable { actions.onDelete(block) }
                        .semantics {
                            contentDescription = deleteLabel
                        },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("🗑", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
        if (interactive && interaction == MathBlockInteraction.EDIT && selected) {
            val accent = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawSelectionFrame(
                    frame = selectionFrame,
                    accent = accent,
                    handleRadius = handleRadius,
                    strokeWidth = frameStroke,
                    rotateMargin = rotateMargin
                )
            }
            if (block.rotationDegrees != 0f && rotationPreview == null) {
                Surface(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (resetAnchor.x - resetHalfWidth).roundToInt(),
                                y = (resetAnchor.y - resetHalfHeight).roundToInt()
                            )
                        }
                        .size(width = 64.dp, height = 28.dp)
                        .testTag("math-reset-rotation-${block.id.value}")
                        .clip(CircleShape)
                        .clickable { actions.onRotate(block.id, 0f) }
                        .semantics {
                            contentDescription = resetRotationLabel
                        },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "↺ ${block.rotationDegrees.roundToInt() % 360}°",
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            RotationHandle(
                block = block,
                pageScale = pageScale,
                anchor = rotateAnchor,
                touchHalf = touchHalf,
                label = rotateLabel,
                onRotationPreview = { rotationPreview = it },
                onRotate = { actions.onRotate(block.id, it) }
            )
            ResizeHandle(
                block = block,
                pageScale = pageScale,
                anchor = resizeAnchor,
                touchHalf = touchHalf,
                label = resizeLabel,
                onResizePreview = { resizePreview = it },
                onResize = { widthPt, heightPt ->
                    actions.onResize(block.id, block.x, block.y, widthPt, heightPt)
                }
            )
        }
    }
}

@Composable
private fun RotationHandle(
    block: MathBlock,
    pageScale: Float,
    anchor: Offset,
    touchHalf: Float,
    label: String,
    onRotationPreview: (Float?) -> Unit,
    onRotate: (Float) -> Unit
) {
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (anchor.x - touchHalf).roundToInt(),
                    y = (anchor.y - touchHalf).roundToInt()
                )
            }
            .size(40.dp)
            .testTag("math-rotate-${block.id.value}")
            .semantics { contentDescription = label }
            .pointerInput(
                block.id,
                pageScale,
                block.rotationDegrees,
                block.x,
                block.y,
                block.width,
                block.height
            ) {
                val center = Offset(
                    x = (block.x + block.width / 2f) * pageScale,
                    y = (block.y + block.height / 2f) * pageScale
                )
                val anchorTopLeft = Offset(anchor.x - touchHalf, anchor.y - touchHalf)
                var startRotation = 0f
                var rawRotation = 0f
                var latestRotation = 0f
                var previousAngle = 0f
                detectDragGestures(
                    onDragStart = { localPosition ->
                        startRotation = block.rotationDegrees
                        rawRotation = startRotation
                        latestRotation = startRotation
                        val pointer = anchorTopLeft + localPosition
                        previousAngle = atan2(pointer.y - center.y, pointer.x - center.x)
                        onRotationPreview(startRotation)
                    },
                    onDragEnd = {
                        onRotate(latestRotation)
                        onRotationPreview(null)
                    },
                    onDragCancel = { onRotationPreview(null) }
                ) { change, _ ->
                    change.consume()
                    val pointer = anchorTopLeft + change.position
                    val angle = atan2(pointer.y - center.y, pointer.x - center.x)
                    val delta = shortestAngleDegrees(
                        Math.toDegrees((angle - previousAngle).toDouble()).toFloat()
                    )
                    previousAngle = angle
                    rawRotation = normalizeDegrees(rawRotation + delta)
                    latestRotation = snapRotation(rawRotation)
                    onRotationPreview(latestRotation)
                }
            }
    )
}

@Composable
private fun ResizeHandle(
    block: MathBlock,
    pageScale: Float,
    anchor: Offset,
    touchHalf: Float,
    label: String,
    onResizePreview: (Pair<Float, Float>?) -> Unit,
    onResize: (Float, Float) -> Unit
) {
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (anchor.x - touchHalf).roundToInt(),
                    y = (anchor.y - touchHalf).roundToInt()
                )
            }
            .size(40.dp)
            .testTag("math-resize-${block.id.value}")
            .semantics { contentDescription = label }
            .pointerInput(block.id, pageScale, block.rotationDegrees) {
                val radians = block.rotationDegrees * PI / 180.0
                val localX = cos(radians).toFloat()
                val localY = sin(radians).toFloat()
                val aspect = block.height / block.width
                var latestWidth = block.width
                var latestHeight = block.height
                detectDragGestures(
                    onDragStart = {
                        latestWidth = block.width
                        latestHeight = block.height
                        onResizePreview(latestWidth to latestHeight)
                    },
                    onDragEnd = {
                        onResize(latestWidth, latestHeight)
                        onResizePreview(null)
                    },
                    onDragCancel = { onResizePreview(null) }
                ) { change, dragAmount ->
                    change.consume()
                    val alongLocalX = dragAmount.x * localX + dragAmount.y * localY
                    val nextWidth = (latestWidth + alongLocalX / pageScale)
                        .coerceAtLeast(MIN_BLOCK_WIDTH_PT)
                    latestWidth = nextWidth
                    latestHeight = nextWidth * aspect
                    onResizePreview(latestWidth to latestHeight)
                }
            }
    )
}

private fun DrawScope.drawSelectionFrame(
    frame: SelectionFrame,
    accent: Color,
    handleRadius: Float,
    strokeWidth: Float,
    rotateMargin: Float
) {
    val topLeft = Offset(
        x = frame.center.x - frame.halfWidth,
        y = frame.center.y - frame.halfHeight
    )
    rotate(frame.rotationDegrees, frame.center) {
        drawRoundRect(
            color = accent,
            topLeft = topLeft,
            size = Size(frame.halfWidth * 2f, frame.halfHeight * 2f),
            cornerRadius = CornerRadius(2f),
            style = Stroke(width = strokeWidth)
        )
        val topCenter = Offset(frame.center.x, frame.center.y - frame.halfHeight)
        val rotateCenter = Offset(topCenter.x, topCenter.y - rotateMargin)
        drawLine(
            color = accent,
            start = topCenter,
            end = rotateCenter,
            strokeWidth = strokeWidth
        )
        drawCircle(color = Color.White, radius = handleRadius, center = rotateCenter)
        drawCircle(
            color = accent,
            radius = handleRadius,
            center = rotateCenter,
            style = Stroke(width = strokeWidth)
        )
        val arcRadius = handleRadius * 0.55f
        drawArc(
            color = accent,
            startAngle = 40f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(rotateCenter.x - arcRadius, rotateCenter.y - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = strokeWidth)
        )
        val resizeCenter = Offset(
            frame.center.x + frame.halfWidth,
            frame.center.y + frame.halfHeight
        )
        drawCircle(color = Color.White, radius = handleRadius, center = resizeCenter)
        drawCircle(
            color = accent,
            radius = handleRadius,
            center = resizeCenter,
            style = Stroke(width = strokeWidth)
        )
        drawLine(
            color = accent,
            start = Offset(resizeCenter.x - 3f, resizeCenter.y + 3f),
            end = Offset(resizeCenter.x + 3f, resizeCenter.y - 3f),
            strokeWidth = strokeWidth
        )
    }
}

private fun normalizeDegrees(degrees: Float): Float {
    var value = degrees % FULL_ROTATION_DEGREES
    if (value < 0f) value += FULL_ROTATION_DEGREES
    return value
}

private fun shortestAngleDegrees(degrees: Float): Float {
    var value = degrees % FULL_ROTATION_DEGREES
    if (value > 180f) value -= FULL_ROTATION_DEGREES
    if (value < -180f) value += FULL_ROTATION_DEGREES
    return value
}

private fun snapRotation(degrees: Float): Float {
    val snapped = (degrees / 90f).roundToInt() * 90f
    val delta = shortestAngleDegrees(degrees - snapped)
    return if (abs(delta) <= ROTATION_SNAP_DEGREES) normalizeDegrees(snapped) else degrees
}
