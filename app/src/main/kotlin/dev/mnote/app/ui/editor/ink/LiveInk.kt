package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.HIGHLIGHTER_ALPHA
import dev.mnote.app.ui.editor.HIGHLIGHTER_SIZE_MULTIPLIER
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.present.server.LiveInkEvent
import dev.mnote.present.server.LiveInkPhase
import java.util.UUID
import kotlin.math.abs

private const val RGB_MASK = 0xFFFFFF
private const val MIN_POINT_DISTANCE = 0.0015f
private const val HEX_RADIX = 16
private const val HEX_WIDTH = 6

private data class LiveBrush(val color: String, val width: Float, val alpha: Float)

/**
 * Observes the page's pointer stream without consuming it, so the Ink engine
 * can keep authoring the wet stroke while the audience receives a vector
 * approximation. Coordinates and width are normalised to the page box.
 */
internal fun Modifier.liveInkObserver(
    pageWidthPt: Float,
    toolConfig: InkToolConfig,
    onLiveInk: (LiveInkEvent) -> Unit
): Modifier = pointerInput(pageWidthPt, toolConfig) {
    val highlighter = toolConfig.tool == DrawingTool.HIGHLIGHTER
    val brush = LiveBrush(
        color = inkColorHex(toolConfig.colorArgb),
        width = toolConfig.sizePt *
            (if (highlighter) HIGHLIGHTER_SIZE_MULTIPLIER else 1f) /
            pageWidthPt,
        alpha = if (highlighter) HIGHLIGHTER_ALPHA else 1f
    )

    fun normalise(position: Offset): Offset {
        val widthPx = size.width.toFloat().coerceAtLeast(1f)
        val heightPx = size.height.toFloat().coerceAtLeast(1f)
        return Offset(
            (position.x / widthPx).coerceIn(0f, 1f),
            (position.y / heightPx).coerceIn(0f, 1f)
        )
    }

    awaitEachGesture {
        val down = awaitFirstDown(
            requireUnconsumed = false,
            pass = PointerEventPass.Initial
        )
        val strokeId = UUID.randomUUID().toString()
        var last = normalise(down.position)
        var completed = false
        onLiveInk(liveEvent(strokeId, LiveInkPhase.START, last, brush))

        try {
            while (!completed) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    break
                }
                if (change.changedToUpIgnoreConsumed()) {
                    last = normalise(change.position)
                    onLiveInk(liveEvent(strokeId, LiveInkPhase.END, last, brush))
                    completed = true
                } else if (change.positionChanged()) {
                    val point = normalise(change.position)
                    if (abs(point.x - last.x) + abs(point.y - last.y) >= MIN_POINT_DISTANCE) {
                        last = point
                        onLiveInk(liveEvent(strokeId, LiveInkPhase.MOVE, point, brush))
                    }
                }
            }
        } finally {
            if (!completed) {
                onLiveInk(liveEvent(strokeId, LiveInkPhase.CANCEL, last, brush))
            }
        }
    }
}

private fun liveEvent(id: String, phase: LiveInkPhase, point: Offset, brush: LiveBrush): LiveInkEvent = LiveInkEvent(
    id = id,
    phase = phase,
    x = point.x,
    y = point.y,
    color = brush.color,
    width = brush.width,
    alpha = brush.alpha
)

internal fun inkColorHex(argb: Int): String {
    val rgb = argb and RGB_MASK
    return "#" + rgb.toString(HEX_RADIX).padStart(HEX_WIDTH, '0')
}
