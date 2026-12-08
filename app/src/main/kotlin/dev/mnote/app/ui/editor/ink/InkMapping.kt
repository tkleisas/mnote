package dev.mnote.app.ui.editor.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.storage.decode
import androidx.ink.storage.encode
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

private fun BrushFamilyId.toInkFamily(): BrushFamily = when (this) {
    BrushFamilyId.PRESSURE_PEN -> StockBrushes.pressurePen()
    BrushFamilyId.HIGHLIGHTER -> StockBrushes.highlighter()
}
