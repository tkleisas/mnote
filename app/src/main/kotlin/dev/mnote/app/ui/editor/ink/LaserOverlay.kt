package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

private const val LASER_ARGB = 0xFFFF2D2D

@Composable
internal fun LaserOverlay(onLaser: (Float, Float, Boolean) -> Unit) {
    var point by remember { mutableStateOf<Offset?>(null) }
    val laserCallback = rememberUpdatedState(onLaser)
    val dotRadius = with(LocalDensity.current) { 12.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                fun normalise(position: Offset): Offset {
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                    return Offset(
                        (position.x / widthPx).coerceIn(0f, 1f),
                        (position.y / heightPx).coerceIn(0f, 1f)
                    )
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var last = normalise(down.position)
                    var completed = false
                    point = down.position
                    laserCallback.value(last.x, last.y, true)

                    try {
                        while (!completed) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                break
                            }
                            change.consume()
                            if (change.changedToUpIgnoreConsumed()) {
                                last = normalise(change.position)
                                laserCallback.value(last.x, last.y, false)
                                point = null
                                completed = true
                            } else if (change.positionChanged()) {
                                last = normalise(change.position)
                                point = change.position
                                laserCallback.value(last.x, last.y, true)
                            }
                        }
                    } finally {
                        if (!completed) {
                            laserCallback.value(last.x, last.y, false)
                            point = null
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            point?.let { position ->
                drawCircle(
                    color = Color(LASER_ARGB),
                    radius = dotRadius,
                    center = position
                )
            }
        }
    }
}
