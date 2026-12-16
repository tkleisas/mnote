@file:Suppress("LongParameterList", "MagicNumber")

package dev.mnote.app.ui.editor.objects

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mnote.core.model.ItemId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val FULL_ROTATION_DEGREES = 360f
private const val ROTATION_SNAP_DEGREES = 4f

internal data class TransformFrame(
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

internal fun DrawScope.drawTransformSelectionFrame(
    frame: TransformFrame,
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

internal fun normalizeRotationDegrees(degrees: Float): Float {
    var value = degrees % FULL_ROTATION_DEGREES
    if (value < 0f) value += FULL_ROTATION_DEGREES
    return value
}

internal fun shortestRotationDelta(degrees: Float): Float {
    var value = degrees % FULL_ROTATION_DEGREES
    if (value > 180f) value -= FULL_ROTATION_DEGREES
    if (value < -180f) value += FULL_ROTATION_DEGREES
    return value
}

internal fun snapRotationDegrees(degrees: Float): Float {
    val snapped = (degrees / 90f).roundToInt() * 90f
    val delta = shortestRotationDelta(degrees - snapped)
    return if (abs(delta) <= ROTATION_SNAP_DEGREES) normalizeRotationDegrees(snapped) else degrees
}

@Composable
internal fun TransformRotationHandle(
    itemId: ItemId,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    rotationDegrees: Float,
    pageScale: Float,
    anchor: Offset,
    touchHalf: Float,
    label: String,
    testTag: String,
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
            .testTag(testTag)
            .semantics { contentDescription = label }
            .pointerInput(itemId, pageScale, rotationDegrees, x, y, width, height) {
                val center = Offset(
                    x = (x + width / 2f) * pageScale,
                    y = (y + height / 2f) * pageScale
                )
                val anchorTopLeft = Offset(anchor.x - touchHalf, anchor.y - touchHalf)
                var startRotation = 0f
                var rawRotation = 0f
                var latestRotation = 0f
                var previousAngle = 0f
                detectDragGestures(
                    onDragStart = { localPosition ->
                        startRotation = rotationDegrees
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
                    val delta = shortestRotationDelta(
                        Math.toDegrees((angle - previousAngle).toDouble()).toFloat()
                    )
                    previousAngle = angle
                    rawRotation = normalizeRotationDegrees(rawRotation + delta)
                    latestRotation = snapRotationDegrees(rawRotation)
                    onRotationPreview(latestRotation)
                }
            }
    )
}

@Composable
internal fun TransformResizeHandle(
    itemId: ItemId,
    width: Float,
    height: Float,
    rotationDegrees: Float,
    pageScale: Float,
    anchor: Offset,
    touchHalf: Float,
    minWidthPt: Float,
    label: String,
    testTag: String,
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
            .testTag(testTag)
            .semantics { contentDescription = label }
            .pointerInput(itemId, pageScale, rotationDegrees) {
                val radians = rotationDegrees * PI / 180.0
                val localX = cos(radians).toFloat()
                val localY = sin(radians).toFloat()
                val aspect = height / width
                var latestWidth = width
                var latestHeight = height
                detectDragGestures(
                    onDragStart = {
                        latestWidth = width
                        latestHeight = height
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
                        .coerceAtLeast(minWidthPt)
                    latestWidth = nextWidth
                    latestHeight = nextWidth * aspect
                    onResizePreview(latestWidth to latestHeight)
                }
            }
    )
}
