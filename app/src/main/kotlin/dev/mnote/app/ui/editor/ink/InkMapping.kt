package dev.mnote.app.ui.editor.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import dev.mnote.core.model.BrushFamilyId
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.NewInkStroke
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

internal fun InkStroke.toInkStroke(): Stroke? = runCatching {
    val inputs = StrokeInputBatch.decode(ByteArrayInputStream(input))
    val brush = Brush.createWithColorIntArgb(
        family = brush.family.toInkFamily(),
        colorIntArgb = brush.colorArgb,
        size = brush.sizePt,
        epsilon = brush.epsilon
    )
    Stroke(brush = brush, inputs = inputs)
}.getOrNull()

internal fun Stroke.toNewInkStroke(): NewInkStroke {
    val family = if (brush.family == StockBrushes.highlighter()) {
        BrushFamilyId.HIGHLIGHTER
    } else {
        BrushFamilyId.PRESSURE_PEN
    }
    return NewInkStroke(
        input = encodedInput(),
        brush = BrushSpec(
            colorArgb = brush.colorIntArgb,
            sizePt = brush.size,
            epsilon = brush.epsilon,
            family = family
        )
    )
}

internal fun Stroke.encodedInput(): ByteArray {
    val output = ByteArrayOutputStream()
    inputs.encode(output)
    return output.toByteArray()
}

internal fun translateEncodedInput(input: ByteArray, dx: Float, dy: Float): ByteArray? =
    transformEncodedInput(input, 0f, 0f, 1f, 1f, dx, dy)

internal fun rotateEncodedInput(input: ByteArray, centerX: Float, centerY: Float, degrees: Float): ByteArray? =
    runCatching {
        val radians = Math.toRadians(degrees.toDouble())
        val cos = kotlin.math.cos(radians).toFloat()
        val sin = kotlin.math.sin(radians).toFloat()
        val batch = StrokeInputBatch.decode(ByteArrayInputStream(input))
        val rotated = MutableStrokeInputBatch()
        for (index in 0 until batch.size) {
            val point = batch[index]
            val dx = point.x - centerX
            val dy = point.y - centerY
            rotated.add(
                point.toolType,
                centerX + dx * cos - dy * sin,
                centerY + dx * sin + dy * cos,
                point.elapsedTimeMillis,
                point.strokeUnitLengthCm,
                point.pressure,
                point.tiltRadians,
                point.orientationRadians
            )
        }
        val output = ByteArrayOutputStream()
        rotated.encode(output)
        output.toByteArray()
    }.getOrNull()

@Suppress("LongParameterList")
internal fun transformEncodedInputAroundRotatedCenter(
    input: ByteArray,
    centerX: Float,
    centerY: Float,
    rotationDegrees: Float,
    scaleX: Float,
    scaleY: Float,
    newCenterX: Float,
    newCenterY: Float
): ByteArray? = runCatching {
    val radians = Math.toRadians(rotationDegrees.toDouble())
    val cos = kotlin.math.cos(radians).toFloat()
    val sin = kotlin.math.sin(radians).toFloat()
    val batch = StrokeInputBatch.decode(ByteArrayInputStream(input))
    val transformed = MutableStrokeInputBatch()
    for (index in 0 until batch.size) {
        val point = batch[index]
        val dx = point.x - centerX
        val dy = point.y - centerY
        val localX = dx * cos + dy * sin
        val localY = -dx * sin + dy * cos
        val scaledX = localX * scaleX
        val scaledY = localY * scaleY
        transformed.add(
            point.toolType,
            newCenterX + scaledX * cos - scaledY * sin,
            newCenterY + scaledX * sin + scaledY * cos,
            point.elapsedTimeMillis,
            point.strokeUnitLengthCm,
            point.pressure,
            point.tiltRadians,
            point.orientationRadians
        )
    }
    val output = ByteArrayOutputStream()
    transformed.encode(output)
    output.toByteArray()
}.getOrNull()

@Suppress("LongParameterList")
internal fun transformEncodedInput(
    input: ByteArray,
    originX: Float,
    originY: Float,
    scaleX: Float,
    scaleY: Float,
    dx: Float = 0f,
    dy: Float = 0f
): ByteArray? = runCatching {
    val batch = StrokeInputBatch.decode(ByteArrayInputStream(input))
    val transformed = MutableStrokeInputBatch()
    for (index in 0 until batch.size) {
        val point = batch[index]
        transformed.add(
            point.toolType,
            originX + (point.x - originX) * scaleX + dx,
            originY + (point.y - originY) * scaleY + dy,
            point.elapsedTimeMillis,
            point.strokeUnitLengthCm,
            point.pressure,
            point.tiltRadians,
            point.orientationRadians
        )
    }
    val output = ByteArrayOutputStream()
    transformed.encode(output)
    output.toByteArray()
}.getOrNull()

@Suppress("LongParameterList")
internal fun transformEncodedInputAroundPoint(
    input: ByteArray,
    centerX: Float,
    centerY: Float,
    degrees: Float,
    dx: Float,
    dy: Float,
    scale: Float = 1f
): ByteArray? = runCatching {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = kotlin.math.cos(radians).toFloat()
    val sin = kotlin.math.sin(radians).toFloat()
    val batch = StrokeInputBatch.decode(ByteArrayInputStream(input))
    val transformed = MutableStrokeInputBatch()
    for (index in 0 until batch.size) {
        val point = batch[index]
        val localX = (point.x - centerX) * scale
        val localY = (point.y - centerY) * scale
        transformed.add(
            point.toolType,
            centerX + localX * cos - localY * sin + dx,
            centerY + localX * sin + localY * cos + dy,
            point.elapsedTimeMillis,
            point.strokeUnitLengthCm,
            point.pressure,
            point.tiltRadians,
            point.orientationRadians
        )
    }
    val output = ByteArrayOutputStream()
    transformed.encode(output)
    output.toByteArray()
}.getOrNull()

@Suppress("LongParameterList")
internal fun Stroke.transformed(
    centerX: Float,
    centerY: Float,
    degrees: Float,
    dx: Float,
    dy: Float,
    scale: Float = 1f
): Stroke? = runCatching {
    val transformedInput = transformEncodedInputAroundPoint(
        encodedInput(),
        centerX,
        centerY,
        degrees,
        dx,
        dy,
        scale
    ) ?: return null
    val inputs = StrokeInputBatch.decode(ByteArrayInputStream(transformedInput))
    Stroke(brush = brush, inputs = inputs)
}.getOrNull()

internal fun Stroke.rotated(centerX: Float, centerY: Float, degrees: Float): Stroke? = runCatching {
    val rotatedInput = rotateEncodedInput(encodedInput(), centerX, centerY, degrees)
        ?: return null
    val inputs = StrokeInputBatch.decode(ByteArrayInputStream(rotatedInput))
    Stroke(brush = brush, inputs = inputs)
}.getOrNull()

internal fun Stroke.translated(dx: Float, dy: Float): Stroke? = runCatching {
    val movedInput = translateEncodedInput(encodedInput(), dx, dy) ?: return null
    val inputs = StrokeInputBatch.decode(ByteArrayInputStream(movedInput))
    Stroke(brush = brush, inputs = inputs)
}.getOrNull()

private fun BrushFamilyId.toInkFamily(): BrushFamily = when (this) {
    BrushFamilyId.PRESSURE_PEN -> StockBrushes.pressurePen()
    BrushFamilyId.HIGHLIGHTER -> StockBrushes.highlighter()
}
