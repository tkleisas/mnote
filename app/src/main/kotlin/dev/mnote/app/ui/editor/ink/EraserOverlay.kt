package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.ink.strokes.Stroke
import dev.mnote.app.ui.editor.ERASER_RADIUS_PT
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Point

@Composable
internal fun EraserOverlay(
    pageScale: Float,
    strokes: SnapshotStateList<Stroke>,
    shapes: List<GeometryShape>,
    onErase: (List<ByteArray>) -> Unit,
    onEraseShapes: (Set<ItemId>) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("eraser-overlay")
            .pointerInput(pageScale, strokes, shapes) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val erased = mutableListOf<ByteArray>()
                    val erasedShapeIds = mutableSetOf<ItemId>()

                    fun eraseAt(position: Offset) {
                        val target = Point(
                            x = position.x / pageScale,
                            y = position.y / pageScale
                        )
                        val removed = strokes.filter { stroke ->
                            isPointNearPolyline(
                                points = stroke.pagePoints(),
                                target = target,
                                radius = ERASER_RADIUS_PT
                            )
                        }
                        if (removed.isNotEmpty()) {
                            strokes.removeAll(removed)
                            removed.forEach { stroke ->
                                val input = stroke.encodedInput()
                                if (erased.none { it.contentEquals(input) }) {
                                    erased += input
                                }
                            }
                        }
                        val targetPoint = dev.mnote.core.model.ShapePoint(target.x, target.y)
                        shapes.forEach { shape ->
                            val hit = GeometryMath.distanceTo(targetPoint, shape) <=
                                ERASER_RADIUS_PT ||
                                (
                                    shape.style.fillColorArgb != null &&
                                        GeometryMath.containsFill(targetPoint, shape)
                                    )
                            if (hit) {
                                erasedShapeIds += shape.id
                            }
                        }
                    }

                    eraseAt(down.position)
                    down.consume()

                    drag(down.id) { change ->
                        eraseAt(change.position)
                        change.consume()
                    }

                    if (erased.isNotEmpty()) {
                        onErase(erased)
                    }
                    if (erasedShapeIds.isNotEmpty()) {
                        onEraseShapes(erasedShapeIds)
                    }
                }
            }
    )
}

internal fun Stroke.pagePoints(): List<Point> = List(inputs.size) { index ->
    val input = inputs[index]
    Point(x = input.x, y = input.y)
}
