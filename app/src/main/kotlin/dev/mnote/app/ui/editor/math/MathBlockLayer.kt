@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MagicNumber"
)

package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    modifier: Modifier = Modifier
) {
    var selectedId by remember { mutableStateOf<ItemId?>(null) }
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
                onSelect = { selectedId = block.id },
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
    onSelect: () -> Unit,
    onPreviewIdChanged: (ItemId?) -> Unit
) {
    var dragOffset by remember(block.id) { mutableStateOf(Offset.Zero) }
    var resizePreview by remember(block.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    var rotationPreview by remember(block.id) { mutableStateOf<Float?>(null) }
    val displayRotation = rotationPreview ?: block.rotationDegrees
    val currentSelected by rememberUpdatedState(selected)
    val displayWidth = resizePreview?.first ?: block.width
    val displayHeight = resizePreview?.second ?: block.height
    LaunchedEffect(dragOffset != Offset.Zero) {
        onPreviewIdChanged(if (dragOffset != Offset.Zero) block.id else null)
    }
    val deleteLabel = stringResource(R.string.math_delete)
    val resizeLabel = stringResource(R.string.math_resize)
    val rotateLabel = stringResource(R.string.math_rotate)
    val density = LocalDensity.current
    val width = with(density) { (displayWidth * pageScale).toDp() }
    val height = with(density) { (displayHeight * pageScale).toDp() }

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(block.id, pageScale) {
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
                .then(
                    if (selected) {
                        Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(2.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .semantics { contentDescription = block.latex }
                .then(gestureModifier)
        ) {
            if (drawContent || dragOffset != Offset.Zero) {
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
            val rotateOffset = with(density) { 8.dp.roundToPx() }
            val rotateMargin = with(density) { 22.dp.roundToPx() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (
                                block.x * pageScale +
                                    dragOffset.x +
                                    displayWidth * pageScale / 2f
                                ).roundToInt() - rotateOffset,
                            y = (
                                block.y * pageScale + dragOffset.y
                                ).roundToInt() - rotateMargin
                        )
                    }
                    .size(16.dp)
                    .testTag("math-rotate-${block.id.value}")
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .pointerInput(block.id, pageScale) {
                        var latestRotation = block.rotationDegrees
                        detectDragGestures(
                            onDragStart = {
                                latestRotation = block.rotationDegrees
                                rotationPreview = latestRotation
                            },
                            onDragEnd = {
                                actions.onRotate(block.id, latestRotation)
                                rotationPreview = null
                            },
                            onDragCancel = { rotationPreview = null }
                        ) { change, dragAmount ->
                            change.consume()
                            latestRotation = (latestRotation + dragAmount.x * 0.5f) % 360f
                            rotationPreview = latestRotation
                        }
                    }
                    .semantics {
                        contentDescription = rotateLabel
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("↻", color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            val handleOffset = with(density) { 8.dp.roundToPx() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (
                                block.x * pageScale +
                                    dragOffset.x +
                                    displayWidth * pageScale
                                ).roundToInt() - handleOffset,
                            y = (
                                block.y * pageScale +
                                    dragOffset.y +
                                    displayHeight * pageScale
                                ).roundToInt() - handleOffset
                        )
                    }
                    .size(16.dp)
                    .testTag("math-resize-${block.id.value}")
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .pointerInput(block.id, pageScale) {
                        var latestSize = block.width to block.height
                        detectDragGestures(
                            onDragStart = {
                                latestSize = block.width to block.height
                                resizePreview = latestSize
                            },
                            onDragEnd = {
                                actions.onResize(
                                    block.id,
                                    block.x,
                                    block.y,
                                    latestSize.first,
                                    latestSize.second
                                )
                                resizePreview = null
                            },
                            onDragCancel = { resizePreview = null }
                        ) { change, dragAmount ->
                            change.consume()
                            val nextWidth = (latestSize.first + dragAmount.x / pageScale)
                                .coerceAtLeast(MIN_BLOCK_WIDTH_PT)
                            val aspect = block.height / block.width
                            latestSize = nextWidth to (nextWidth * aspect)
                            resizePreview = latestSize
                        }
                    }
                    .semantics {
                        contentDescription = resizeLabel
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("⤡", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}
