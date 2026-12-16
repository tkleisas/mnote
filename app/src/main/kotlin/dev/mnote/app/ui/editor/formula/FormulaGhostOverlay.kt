@file:Suppress("LongMethod", "MagicNumber")

package dev.mnote.app.ui.editor.formula

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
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
import java.time.Instant
import kotlin.math.roundToInt

@Composable
internal fun FormulaGhostOverlay(
    ghost: FormulaGhost,
    pageScale: Float,
    actions: FormulaGhostActions,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scale = pageScale
    val widthDp = with(density) { (ghost.width * scale).toDp() }
    val heightDp = with(density) { (ghost.height * scale).toDp() }
    val boundsLeft = (ghost.bounds.left * scale).roundToInt()
    val boundsTop = (ghost.bounds.top * scale).roundToInt()
    val boundsWidthDp = with(density) { (ghost.bounds.width * scale).toDp() }
    val boundsHeightDp = with(density) { (ghost.bounds.height * scale).toDp() }
    val ghostColor = MaterialTheme.colorScheme.primary.toArgb()
    val left = (ghost.x * scale).roundToInt()
    val top = (ghost.y * scale).roundToInt()
    val block = remember(ghost) {
        MathBlock(
            id = ItemId("formula-ghost"),
            z = 0,
            x = 0f,
            y = 0f,
            width = ghost.width,
            height = ghost.height,
            latex = ghost.latex,
            svg = ghost.svg,
            svgWidth = ghost.svgWidth,
            svgHeight = ghost.svgHeight,
            createdAt = Instant.EPOCH
        )
    }
    val currentWidth by rememberUpdatedState(ghost.width)
    val approveLabel = stringResource(R.string.formula_assist_approve)
    val dismissLabel = stringResource(R.string.formula_assist_dismiss)
    val editLabel = stringResource(R.string.formula_assist_edit)
    val resizeLabel = stringResource(R.string.formula_assist_resize)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(boundsLeft, boundsTop) }
                .size(width = boundsWidthDp, height = boundsHeightDp)
                .background(Color.White.copy(alpha = 0.8f))
        )
        Box(
            modifier = Modifier
                .offset { IntOffset(left, top) }
                .size(width = widthDp, height = heightDp)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(4.dp)
                )
        ) {
            Canvas(
                modifier = Modifier
                    .size(width = widthDp, height = heightDp)
                    .alpha(0.72f)
            ) {
                MathBlockRenderer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    block = block,
                    scale = scale,
                    tintArgb = ghostColor
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(28.dp)
                    .pointerInput(ghost.candidateId, scale) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            actions.onResize(currentWidth + dragAmount.x / scale)
                        }
                    }
                    .semantics { contentDescription = resizeLabel },
                contentAlignment = Alignment.Center
            ) {
                Text("◢", color = MaterialTheme.colorScheme.primary)
            }
        }

        val toolbarOffset = if (top >= 56) {
            top - 52
        } else {
            top + with(density) { heightDp.roundToPx() } + 4
        }
        Surface(
            modifier = Modifier
                .offset { IntOffset(left, toolbarOffset) }
                .padding(2.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.formula_assist_title),
                    modifier = Modifier.padding(start = 10.dp),
                    style = MaterialTheme.typography.labelMedium
                )
                TextButton(
                    onClick = actions.onEdit,
                    modifier = Modifier
                        .testTag("formula-ghost-edit")
                        .semantics { contentDescription = editLabel }
                ) {
                    Text("✎", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(
                    onClick = actions.onApprove,
                    modifier = Modifier.semantics { contentDescription = approveLabel }
                ) {
                    Text("✓", color = MaterialTheme.colorScheme.primary)
                }
                TextButton(
                    onClick = actions.onDismiss,
                    modifier = Modifier.semantics { contentDescription = dismissLabel }
                ) {
                    Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
