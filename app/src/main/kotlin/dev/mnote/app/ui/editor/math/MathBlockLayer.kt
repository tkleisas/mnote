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
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import dev.mnote.app.ui.editor.objects.FULL_ROTATION_DEGREES
import dev.mnote.app.ui.editor.objects.TransformFrame
import dev.mnote.app.ui.editor.objects.TransformResizeHandle
import dev.mnote.app.ui.editor.objects.TransformRotationHandle
import dev.mnote.app.ui.editor.objects.drawTransformSelectionFrame
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import kotlin.math.roundToInt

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
    lockedIds: Set<ItemId> = emptySet(),
    staleIds: Set<ItemId> = emptySet(),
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
                locked = block.id in lockedIds,
                stale = block.id in staleIds,
                onSelect = { selectedId = block.id },
                onGroupTap = onGroupTap,
                onPreviewIdChanged = onPreviewIdChanged
            )
        }
    }
}

private const val MIN_BLOCK_WIDTH_PT = 24f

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
    locked: Boolean,
    stale: Boolean,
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
    val staleLabel = stringResource(R.string.math_kernel_result_stale)
    val density = LocalDensity.current
    val width = with(density) { (displayWidth * pageScale).toDp() }
    val height = with(density) { (displayHeight * pageScale).toDp() }
    val handleRadius = with(density) { 8.dp.toPx() }
    val frameStroke = with(density) { 1.dp.toPx() }
    val rotateMargin = with(density) { 24.dp.toPx() }
    val touchHalf = with(density) { 20.dp.toPx() }
    val resetHalfWidth = with(density) { 32.dp.toPx() }
    val resetHalfHeight = with(density) { 14.dp.toPx() }

    val selectionFrame = TransformFrame(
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

    val gestureModifier = if (interactive && !locked) {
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
            if (stale) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                        .testTag("math-stale-${block.id.value}")
                        .semantics { contentDescription = staleLabel },
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    tonalElevation = 2.dp
                ) {
                    Text(
                        text = "!",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
                drawTransformSelectionFrame(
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
            TransformRotationHandle(
                itemId = block.id,
                x = block.x,
                y = block.y,
                width = block.width,
                height = block.height,
                rotationDegrees = block.rotationDegrees,
                pageScale = pageScale,
                anchor = rotateAnchor,
                touchHalf = touchHalf,
                label = rotateLabel,
                testTag = "math-rotate-${block.id.value}",
                onRotationPreview = { rotationPreview = it },
                onRotate = { actions.onRotate(block.id, it) }
            )
            TransformResizeHandle(
                itemId = block.id,
                width = block.width,
                height = block.height,
                rotationDegrees = block.rotationDegrees,
                pageScale = pageScale,
                anchor = resizeAnchor,
                touchHalf = touchHalf,
                minWidthPt = MIN_BLOCK_WIDTH_PT,
                label = resizeLabel,
                testTag = "math-resize-${block.id.value}",
                onResizePreview = { resizePreview = it },
                onResize = { widthPt, heightPt ->
                    actions.onResize(block.id, block.x, block.y, widthPt, heightPt)
                }
            )
        }
    }
}
