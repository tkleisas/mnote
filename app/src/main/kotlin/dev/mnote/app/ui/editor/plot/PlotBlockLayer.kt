@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MagicNumber"
)

package dev.mnote.app.ui.editor.plot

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
import dev.mnote.app.plot.PlotRenderer
import dev.mnote.app.plot.accessibilityLabel
import dev.mnote.app.ui.editor.objects.FULL_ROTATION_DEGREES
import dev.mnote.app.ui.editor.objects.TransformFrame
import dev.mnote.app.ui.editor.objects.TransformResizeHandle
import dev.mnote.app.ui.editor.objects.TransformRotationHandle
import dev.mnote.app.ui.editor.objects.drawTransformSelectionFrame
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.PlotBlock
import kotlin.math.roundToInt

@Composable
internal fun PlotBlockLayer(
    plots: List<PlotBlock>,
    pageScale: Float,
    actions: PlotBlockActions,
    interactive: Boolean,
    interaction: PlotBlockInteraction = PlotBlockInteraction.EDIT,
    drawContent: Boolean = true,
    stalePlotIds: Set<ItemId> = emptySet(),
    onPreviewIdChanged: (ItemId?) -> Unit = {},
    groupIds: Map<ItemId, String> = emptyMap(),
    lockedIds: Set<ItemId> = emptySet(),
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
        plots.forEach { plot ->
            PlotBlockBox(
                plot = plot,
                pageScale = pageScale,
                actions = actions,
                interactive = interactive,
                interaction = interaction,
                drawContent = drawContent,
                stale = plot.id in stalePlotIds,
                selected = plot.id == selectedId,
                groupId = groupIds[plot.id],
                locked = plot.id in lockedIds,
                onSelect = { selectedId = plot.id },
                onGroupTap = onGroupTap,
                onPreviewIdChanged = onPreviewIdChanged
            )
        }
    }
}

private const val MIN_IMAGE_WIDTH_PT = 24f

@Composable
private fun PlotBlockBox(
    plot: PlotBlock,
    pageScale: Float,
    actions: PlotBlockActions,
    interactive: Boolean,
    interaction: PlotBlockInteraction,
    drawContent: Boolean,
    stale: Boolean,
    selected: Boolean,
    groupId: String?,
    locked: Boolean,
    onSelect: () -> Unit,
    onGroupTap: (String) -> Unit,
    onPreviewIdChanged: (ItemId?) -> Unit
) {
    var dragOffset by remember(plot.id) { mutableStateOf(Offset.Zero) }
    var resizePreview by remember(plot.id) { mutableStateOf<Pair<Float, Float>?>(null) }
    var rotationPreview by remember(plot.id) { mutableStateOf<Float?>(null) }
    val displayRotation = rotationPreview ?: plot.rotationDegrees
    val currentSelected by rememberUpdatedState(selected)
    val displayWidth = resizePreview?.first ?: plot.width
    val displayHeight = resizePreview?.second ?: plot.height
    val previewing = dragOffset != Offset.Zero || resizePreview != null || rotationPreview != null
    LaunchedEffect(previewing) {
        onPreviewIdChanged(if (previewing) plot.id else null)
    }
    val density = LocalDensity.current
    val width = with(density) { (displayWidth * pageScale).toDp() }
    val height = with(density) { (displayHeight * pageScale).toDp() }
    val handleRadius = with(density) { 8.dp.toPx() }
    val frameStroke = with(density) { 1.dp.toPx() }
    val rotateMargin = with(density) { 24.dp.toPx() }
    val touchHalf = with(density) { 20.dp.toPx() }
    val resetHalfWidth = with(density) { 32.dp.toPx() }
    val resetHalfHeight = with(density) { 14.dp.toPx() }
    val plotLabel = stringResource(
        R.string.plot_content_description_label,
        plot.accessibilityLabel()
    )
    val deleteLabel = stringResource(R.string.plot_delete)
    val styleLabel = stringResource(R.string.plot_style)
    val duplicateLabel = stringResource(R.string.plot_duplicate)
    val resizeLabel = stringResource(R.string.plot_resize)
    val rotateLabel = stringResource(R.string.plot_rotate)
    val resetRotationLabel = stringResource(R.string.plot_reset_rotation)

    val selectionFrame = TransformFrame(
        center = Offset(
            x = (plot.x + displayWidth / 2f) * pageScale + dragOffset.x,
            y = (plot.y + displayHeight / 2f) * pageScale + dragOffset.y
        ),
        halfWidth = displayWidth * pageScale / 2f,
        halfHeight = displayHeight * pageScale / 2f,
        rotationDegrees = displayRotation
    )
    val interactionFrame = selectionFrame.copy(rotationDegrees = plot.rotationDegrees)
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
        Modifier.pointerInput(plot.id, pageScale, groupId) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var total = Offset.Zero
                drag(down.id) { change ->
                    total += change.positionChange()
                    dragOffset = total
                    change.consume()
                }
                if (total.getDistance() < viewConfiguration.touchSlop) {
                    if (interaction == PlotBlockInteraction.EDIT && !currentSelected) {
                        if (groupId != null) onGroupTap(groupId) else onSelect()
                    }
                } else {
                    actions.onMove(
                        plot.id,
                        plot.x + total.x / pageScale,
                        plot.y + total.y / pageScale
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
                        x = (plot.x * pageScale + dragOffset.x).roundToInt(),
                        y = (plot.y * pageScale + dragOffset.y).roundToInt()
                    )
                }
                .size(width = width, height = height)
                .testTag("plot-content-${plot.id.value}")
                .semantics { contentDescription = plotLabel }
                .then(gestureModifier)
        ) {
            if (drawContent || previewing) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    PlotRenderer.draw(
                        canvas = drawContext.canvas.nativeCanvas,
                        block = plot.copy(
                            x = 0f,
                            y = 0f,
                            width = displayWidth,
                            height = displayHeight,
                            rotationDegrees = displayRotation
                        ),
                        scale = pageScale,
                        stale = stale
                    )
                }
            }
        }
        if (interactive && interaction == PlotBlockInteraction.EDIT && selected) {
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
            if (plot.rotationDegrees != 0f && rotationPreview == null) {
                Surface(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (resetAnchor.x - resetHalfWidth).roundToInt(),
                                y = (resetAnchor.y - resetHalfHeight).roundToInt()
                            )
                        }
                        .size(width = 64.dp, height = 28.dp)
                        .testTag("plot-reset-rotation-${plot.id.value}")
                        .clip(CircleShape)
                        .clickable { actions.onRotate(plot.id, 0f) }
                        .semantics { contentDescription = resetRotationLabel },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "↺ ${plot.rotationDegrees.roundToInt() % 360}°",
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            TransformRotationHandle(
                itemId = plot.id,
                x = plot.x,
                y = plot.y,
                width = plot.width,
                height = plot.height,
                rotationDegrees = plot.rotationDegrees,
                pageScale = pageScale,
                anchor = rotateAnchor,
                touchHalf = touchHalf,
                label = rotateLabel,
                testTag = "plot-rotate-${plot.id.value}",
                onRotationPreview = { rotationPreview = it },
                onRotate = { actions.onRotate(plot.id, it) }
            )
            TransformResizeHandle(
                itemId = plot.id,
                width = plot.width,
                height = plot.height,
                rotationDegrees = plot.rotationDegrees,
                pageScale = pageScale,
                anchor = resizeAnchor,
                touchHalf = touchHalf,
                minWidthPt = MIN_IMAGE_WIDTH_PT,
                label = resizeLabel,
                testTag = "plot-resize-${plot.id.value}",
                onResizePreview = { resizePreview = it },
                onResize = { widthPt, heightPt ->
                    actions.onResize(plot.id, plot.x, plot.y, widthPt, heightPt)
                }
            )
        }
        if (interactive && selected && interaction == PlotBlockInteraction.EDIT) {
            val styleHalf = with(density) { 14.dp.toPx() }
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (plot.x * pageScale + dragOffset.x - styleHalf).roundToInt(),
                            y = (plot.y * pageScale + dragOffset.y - styleHalf).roundToInt()
                        )
                    }
                    .size(28.dp)
                    .clip(CircleShape)
                    .testTag("plot-style-${plot.id.value}")
                    .clickable { actions.onEditStyle(plot) }
                    .semantics { contentDescription = styleLabel },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 2.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("🎨", color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            val duplicateHalf = with(density) { 14.dp.toPx() }
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (
                                plot.x * pageScale +
                                    dragOffset.x +
                                    displayWidth * pageScale
                                ).roundToInt() - (duplicateHalf * 4).roundToInt(),
                            y = (plot.y * pageScale + dragOffset.y).roundToInt()
                        )
                    }
                    .size(28.dp)
                    .clip(CircleShape)
                    .testTag("plot-duplicate-${plot.id.value}")
                    .clickable { actions.onDuplicate(plot) }
                    .semantics { contentDescription = duplicateLabel },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 2.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⧉", color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            val deleteHalf = with(density) { 12.dp.toPx() }
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (
                                plot.x * pageScale +
                                    dragOffset.x +
                                    displayWidth * pageScale
                                ).roundToInt() - (deleteHalf * 2).roundToInt(),
                            y = (plot.y * pageScale + dragOffset.y).roundToInt()
                        )
                    }
                    .size(24.dp)
                    .clip(CircleShape)
                    .testTag("plot-delete-${plot.id.value}")
                    .clickable { actions.onDelete(plot) }
                    .semantics { contentDescription = deleteLabel },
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
}
