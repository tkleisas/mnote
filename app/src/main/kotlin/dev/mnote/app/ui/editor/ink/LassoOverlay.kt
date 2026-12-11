@file:Suppress("LongMethod", "LongParameterList")

package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.ink.strokes.Stroke as InkStroke
import dev.mnote.app.R
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Point

private const val MIN_LASSO_POINTS = 3
private const val DASH_ON = 12f
private const val DASH_OFF = 8f

@Suppress("LongMethod")
@Composable
internal fun LassoOverlay(
    pageScale: Float,
    strokes: SnapshotStateList<InkStroke>,
    selectableCount: Int,
    state: LassoState,
    actions: LassoActions,
    mathBlocks: List<MathBlock> = emptyList(),
    modifier: Modifier = Modifier
) {
    var lassoPath by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val accent = MaterialTheme.colorScheme.primary

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .lassoGestures(
                    pageScale = pageScale,
                    strokes = strokes,
                    selectableCount = selectableCount,
                    mathBlocks = mathBlocks,
                    selection = state.selection,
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
                    .orEmpty()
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
                Row {
                    if (selection.mathIds.isNotEmpty()) {
                        TextButton(
                            onClick = { actions.onDeleteMath(selection.mathIds) },
                            modifier = Modifier.testTag("lasso-delete-math")
                        ) {
                            Text(stringResource(R.string.delete_selection))
                        }
                    } else {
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
                            modifier = androidx.compose.ui.Modifier
                                .testTag("lasso-recognize-formula")
                        ) {
                            Text(stringResource(R.string.formula_assist_lasso_action))
                        }
                        TextButton(onClick = { actions.onDuplicate(selection.indices) }) {
                            Text(stringResource(R.string.duplicate_selection))
                        }
                        TextButton(onClick = { actions.onDelete(selection.indices) }) {
                            Text(stringResource(R.string.delete_selection))
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.lassoGestures(
    pageScale: Float,
    strokes: SnapshotStateList<InkStroke>,
    selectableCount: Int,
    mathBlocks: List<MathBlock>,
    selection: LassoSelection?,
    actions: LassoActions,
    onPath: (List<Offset>) -> Unit
): Modifier = pointerInput(pageScale, selection, selectableCount, mathBlocks) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val active = selection
        val downPage = Point(
            x = down.position.x / pageScale,
            y = down.position.y / pageScale
        )
        if (active != null && active.bounds.contains(downPage)) {
            var offset = Offset.Zero
            drag(down.id) { change ->
                val delta = change.positionChange()
                offset += Offset(x = delta.x / pageScale, y = delta.y / pageScale)
                actions.onDragOffsetChange(offset)
                change.consume()
            }
            if (offset != Offset.Zero) {
                actions.onMove(active.indices, offset)
            }
            actions.onDragOffsetChange(Offset.Zero)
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
        val selected = if (polygon.size >= MIN_LASSO_POINTS) {
            (0 until minOf(strokes.size, selectableCount))
                .filter { index ->
                    LassoGeometry.polylineSelected(strokes[index].pagePoints(), polygon)
                }
                .toSet()
        } else {
            emptySet()
        }
        val selectedMath = if (polygon.size >= MIN_LASSO_POINTS) {
            mathBlocks.filter { block ->
                val points = listOf(
                    Point(block.x, block.y),
                    Point(block.x + block.width, block.y),
                    Point(block.x, block.y + block.height),
                    Point(block.x + block.width, block.y + block.height),
                    Point(block.x + block.width / 2f, block.y + block.height / 2f)
                )
                points.any { LassoGeometry.contains(polygon, it) }
            }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val inkBounds = selected
            .flatMap { strokes[it].pagePoints() }
            .let(LassoGeometry::bounds)
        val mathBounds = selectedMath
            .mapNotNull { id -> mathBlocks.firstOrNull { it.id == id } }
            .flatMap { block ->
                listOf(
                    Point(block.x, block.y),
                    Point(block.x + block.width, block.y + block.height)
                )
            }
            .let(LassoGeometry::bounds)
        val bounds = when {
            inkBounds == null -> mathBounds
            mathBounds == null -> inkBounds
            else -> inkBounds.union(mathBounds)
        }
        actions.onSelectionChange(
            if ((selected.isEmpty() && selectedMath.isEmpty()) || bounds == null) {
                null
            } else {
                LassoSelection(selected, bounds, selectedMath)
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
    selectedStrokes: List<InkStroke>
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
            selectedStrokes = selectedStrokes
        )
    }
}

private fun DrawScope.drawSelection(
    accent: Color,
    selection: LassoSelection,
    dragOffset: Offset,
    pageScale: Float,
    selectedStrokes: List<InkStroke>
) {
    val offsetX = dragOffset.x * pageScale
    val offsetY = dragOffset.y * pageScale
    val left = selection.bounds.left * pageScale + offsetX
    val top = selection.bounds.top * pageScale + offsetY
    val width = (selection.bounds.right - selection.bounds.left) * pageScale
    val height = (selection.bounds.bottom - selection.bounds.top) * pageScale
    drawRect(
        color = accent.copy(alpha = 0.06f),
        topLeft = Offset(left, top),
        size = Size(width, height)
    )
    selectedStrokes.forEach { stroke ->
        drawSelectedStroke(stroke, accent, offsetX, offsetY, pageScale)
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
