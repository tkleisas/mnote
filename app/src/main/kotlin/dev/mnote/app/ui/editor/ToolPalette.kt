@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.ui.editor.chrome.ChromePlacement
import dev.mnote.app.ui.editor.chrome.PlacementBounds
import kotlin.math.roundToInt

@Composable
internal fun ToolPaletteHost(
    state: EditorUiState,
    preferences: ChromePreferences,
    expanded: Boolean,
    actions: PaletteActions
) {
    var hostCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var paletteCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragOffset by remember(preferences.paletteMode) { mutableStateOf(Offset.Zero) }
    val currentPreferences by rememberUpdatedState(preferences)
    val currentActions by rememberUpdatedState(actions)

    val dragModifier = if (preferences.paletteMode == PaletteMode.DOCKED) {
        Modifier
    } else {
        Modifier.pointerInput(preferences.paletteMode) {
            detectDragGestures(
                onDragCancel = { dragOffset = Offset.Zero },
                onDragEnd = {
                    val host = hostCoordinates
                    val palette = paletteCoordinates
                    if (host != null && palette != null) {
                        commitPlacement(
                            hostBounds = host.boundsInRoot(),
                            paletteBounds = palette.boundsInRoot(),
                            preferences = currentPreferences,
                            actions = currentActions
                        )
                    }
                    dragOffset = Offset.Zero
                }
            ) { change, dragAmount ->
                change.consume()
                dragOffset += dragAmount
            }
        }
    }

    val alignment = paletteAlignment(preferences)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { hostCoordinates = it }
    ) {
        ToolPaletteSurface(
            state = state,
            preferences = preferences,
            expanded = expanded,
            actions = actions,
            dragModifier = dragModifier,
            modifier = Modifier
                .align(alignment)
                .offset {
                    IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
                }
                .onGloballyPositioned { paletteCoordinates = it }
        )
    }
}

private fun commitPlacement(
    hostBounds: Rect,
    paletteBounds: Rect,
    preferences: ChromePreferences,
    actions: PaletteActions
) {
    val x = paletteBounds.left - hostBounds.left
    val y = paletteBounds.top - hostBounds.top
    val placementBounds = PlacementBounds(
        itemWidth = paletteBounds.width,
        itemHeight = paletteBounds.height,
        boundsWidth = hostBounds.width,
        boundsHeight = hostBounds.height,
        margin = 0f
    )
    when (preferences.paletteMode) {
        PaletteMode.EDGE_SNAP -> {
            val side = ChromePlacement.snapSide(
                centerX = x + paletteBounds.width / 2f,
                boundsWidth = hostBounds.width
            )
            actions.placement.onEdgePlacement(side, ChromePlacement.edgeFraction(y, placementBounds))
        }

        PaletteMode.FLOATING -> {
            val fractions = ChromePlacement.freeFractions(Offset(x, y), placementBounds)
            actions.placement.onFreePlacement(fractions.first, fractions.second)
        }

        PaletteMode.DOCKED -> Unit
    }
}

private fun paletteAlignment(preferences: ChromePreferences): BiasAlignment {
    val sideBias = if (preferences.paletteSide == PaletteSide.LEFT) -1f else 1f
    return when (preferences.paletteMode) {
        PaletteMode.EDGE_SNAP -> BiasAlignment(
            horizontalBias = sideBias,
            verticalBias = preferences.edgeY * 2f - 1f
        )

        PaletteMode.FLOATING -> BiasAlignment(
            horizontalBias = preferences.paletteX * 2f - 1f,
            verticalBias = preferences.paletteY * 2f - 1f
        )

        PaletteMode.DOCKED -> BiasAlignment(
            horizontalBias = sideBias,
            verticalBias = preferences.edgeY * 2f - 1f
        )
    }
}

@Composable
private fun ToolPaletteSurface(
    state: EditorUiState,
    preferences: ChromePreferences,
    expanded: Boolean,
    actions: PaletteActions,
    dragModifier: Modifier,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 10.dp
    ) {
        when {
            preferences.paletteMode == PaletteMode.DOCKED && !expanded -> DockedPaletteRail(
                state = state,
                preferences = preferences,
                actions = actions
            )

            !expanded -> CompactPalette(
                state = state,
                actions = actions,
                dragModifier = dragModifier
            )

            else -> ExpandedPalette(
                state = state,
                actions = actions,
                dragModifier = dragModifier,
                showDragHandle = preferences.paletteMode != PaletteMode.DOCKED
            )
        }
    }
}

@Composable
private fun CompactPalette(state: EditorUiState, actions: PaletteActions, dragModifier: Modifier) {
    val toolConfig = state.toolConfig
    val expandDescription = stringResource(R.string.palette_expand)
    Row(
        modifier = Modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DragHandle(dragModifier)
        Text(
            text = stringResource(toolConfig.tool.labelRes()),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(8.dp))
        PaletteColorDot(colorArgb = toolConfig.colorArgb, size = 20.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(sizeLabelRes(toolConfig.sizePt)),
            style = MaterialTheme.typography.labelMedium
        )
        HistoryButtons(
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            history = actions.history
        )
        TextButton(
            onClick = { actions.onExpandedChange(true) },
            modifier = Modifier.semantics {
                contentDescription = expandDescription
            },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Text("▾")
        }
    }
}

@Composable
private fun ExpandedPalette(
    state: EditorUiState,
    actions: PaletteActions,
    dragModifier: Modifier,
    showDragHandle: Boolean
) {
    val toolConfig = state.toolConfig
    Column(
        modifier = Modifier
            .width(280.dp)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PaletteHeader(
            actions = actions,
            dragModifier = dragModifier,
            showDragHandle = showDragHandle,
            canUndo = state.canUndo,
            canRedo = state.canRedo
        )
        PaletteToolChips(toolConfig = toolConfig, actions = actions)
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            InkColors.forEach { color ->
                InkColorSwatch(
                    colorArgb = color,
                    selected = color == toolConfig.colorArgb,
                    label = stringResource(colorLabelRes(color)),
                    onClick = { actions.ink.onColorSelected(color) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InkSizes.forEach { size ->
                FilterChip(
                    selected = size == toolConfig.sizePt,
                    onClick = { actions.ink.onSizeSelected(size) },
                    label = { Text(stringResource(sizeShortLabelRes(size))) }
                )
            }
        }
    }
}

@Composable
private fun PaletteHeader(
    actions: PaletteActions,
    dragModifier: Modifier,
    showDragHandle: Boolean,
    canUndo: Boolean,
    canRedo: Boolean
) {
    val collapseDescription = stringResource(R.string.palette_collapse)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showDragHandle) {
            DragHandle(dragModifier)
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = stringResource(R.string.palette_title),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.weight(1f))
        HistoryButtons(
            canUndo = canUndo,
            canRedo = canRedo,
            history = actions.history
        )
        TextButton(
            onClick = { actions.onExpandedChange(false) },
            modifier = Modifier.semantics {
                contentDescription = collapseDescription
            },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Text("▴")
        }
    }
}

@Composable
private fun PaletteToolChips(toolConfig: InkToolConfig, actions: PaletteActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrawingTool.entries.forEach { tool ->
            ToolChip(
                tool = tool,
                selected = tool == toolConfig.tool,
                onClick = { actions.ink.onToolSelected(tool) }
            )
        }
    }
}

@Composable
private fun ToolChip(tool: DrawingTool, selected: Boolean, onClick: () -> Unit) {
    val label = stringResource(tool.labelRes())
    val tint = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .size(52.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        tonalElevation = if (selected) 1.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            ToolGlyph(tool = tool, tint = tint)
        }
    }
}

@Composable
private fun ToolGlyph(tool: DrawingTool, tint: Color) {
    Canvas(modifier = Modifier.size(30.dp)) {
        when (tool) {
            DrawingTool.PEN -> drawPenGlyph(tint)
            DrawingTool.HIGHLIGHTER -> drawHighlighterGlyph(tint)
            DrawingTool.ERASER -> drawEraserGlyph(tint)
            DrawingTool.LASSO -> drawLassoGlyph(tint)
        }
    }
}

private fun DrawScope.drawPenGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    rotate(degrees = -45f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.25f),
            topLeft = Offset(width * 0.26f, height * 0.43f),
            size = Size(width * 0.44f, height * 0.14f),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
        drawRect(
            color = tint,
            topLeft = Offset(width * 0.70f, height * 0.42f),
            size = Size(width * 0.12f, height * 0.16f)
        )
        val nib = Path().apply {
            moveTo(width * 0.82f, height * 0.42f)
            lineTo(width * 0.94f, height * 0.50f)
            lineTo(width * 0.82f, height * 0.58f)
            close()
        }
        drawPath(path = nib, color = tint)
    }
}

private fun DrawScope.drawHighlighterGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    rotate(degrees = -45f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.35f),
            topLeft = Offset(width * 0.18f, height * 0.37f),
            size = Size(width * 0.50f, height * 0.26f),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRect(
            color = tint,
            topLeft = Offset(width * 0.68f, height * 0.40f),
            size = Size(width * 0.16f, height * 0.20f)
        )
    }
    drawLine(
        color = tint.copy(alpha = 0.35f),
        start = Offset(width * 0.12f, height * 0.86f),
        end = Offset(width * 0.52f, height * 0.86f),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawLassoGlyph(tint: Color) {
    drawOval(
        color = tint,
        topLeft = Offset(size.width * 0.16f, size.height * 0.18f),
        size = Size(size.width * 0.56f, size.height * 0.48f),
        style = Stroke(width = 2.4.dp.toPx())
    )
    drawLine(
        color = tint,
        start = Offset(size.width * 0.58f, size.height * 0.62f),
        end = Offset(size.width * 0.82f, size.height * 0.86f),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawEraserGlyph(tint: Color) {
    val width = size.width
    val height = size.height
    val stroke = 2.4.dp.toPx()
    rotate(degrees = -25f) {
        drawRoundRect(
            color = tint.copy(alpha = 0.2f),
            topLeft = Offset(width * 0.18f, height * 0.38f),
            size = Size(width * 0.64f, height * 0.30f),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(width * 0.18f, height * 0.38f),
            size = Size(width * 0.64f, height * 0.30f),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = Offset(width * 0.50f, height * 0.38f),
            end = Offset(width * 0.50f, height * 0.68f),
            strokeWidth = stroke
        )
    }
}

@Composable
private fun DockedPaletteRail(state: EditorUiState, preferences: ChromePreferences, actions: PaletteActions) {
    val toolConfig = state.toolConfig
    val toolLabel = stringResource(toolConfig.tool.labelRes())
    val colorLabel = stringResource(colorLabelRes(toolConfig.colorArgb))
    val sizeLabel = stringResource(sizeLabelRes(toolConfig.sizePt))
    val description = stringResource(
        R.string.palette_rail_description,
        toolLabel,
        colorLabel,
        sizeLabel
    )
    Column(
        modifier = Modifier
            .width(48.dp)
            .height(136.dp)
            .clickable { actions.onExpandedChange(true) }
            .semantics { contentDescription = description }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = toolLabel.take(1),
            style = MaterialTheme.typography.titleMedium
        )
        PaletteColorDot(colorArgb = toolConfig.colorArgb, size = 24.dp)
        Text(
            text = if (preferences.paletteSide == PaletteSide.LEFT) "›" else "‹",
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun HistoryButtons(canUndo: Boolean, canRedo: Boolean, history: HistoryActions) {
    val undoDescription = stringResource(R.string.undo)
    val redoDescription = stringResource(R.string.redo)
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = history.onUndo,
            enabled = canUndo,
            modifier = Modifier.semantics { contentDescription = undoDescription },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Text("↶")
        }
        TextButton(
            onClick = history.onRedo,
            enabled = canRedo,
            modifier = Modifier.semantics { contentDescription = redoDescription },
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            Text("↷")
        }
    }
}

@Composable
private fun DragHandle(modifier: Modifier) {
    val description = stringResource(R.string.palette_drag_handle)
    Box(
        modifier = modifier
            .size(40.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(width = 14.dp, height = 2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant)
                )
            }
        }
    }
}

@Composable
private fun PaletteColorDot(colorArgb: Int, size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(colorArgb))
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
    )
}
