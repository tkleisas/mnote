package dev.mnote.app.ui.editor.chrome

import androidx.compose.ui.geometry.Offset
import dev.mnote.app.settings.PaletteSide
import kotlin.math.roundToInt

internal data class PlacementBounds(
    val itemWidth: Float,
    val itemHeight: Float,
    val boundsWidth: Float,
    val boundsHeight: Float,
    val margin: Float
) {
    val maxX: Float = (boundsWidth - itemWidth - margin).coerceAtLeast(margin)
    val maxY: Float = (boundsHeight - itemHeight - margin).coerceAtLeast(margin)
    val availableX: Float = (maxX - margin).coerceAtLeast(0f)
    val availableY: Float = (maxY - margin).coerceAtLeast(0f)
}

internal object ChromePlacement {
    private const val FRACTION_PRECISION = 1_000f

    fun clampOffset(offset: Offset, bounds: PlacementBounds): Offset = Offset(
        offset.x.coerceIn(bounds.margin, bounds.maxX),
        offset.y.coerceIn(bounds.margin, bounds.maxY)
    )

    fun snapSide(centerX: Float, boundsWidth: Float): PaletteSide =
        if (centerX < boundsWidth / 2f) PaletteSide.LEFT else PaletteSide.RIGHT

    fun edgeOffset(side: PaletteSide, verticalFraction: Float, bounds: PlacementBounds): Offset {
        val x = if (side == PaletteSide.LEFT) bounds.margin else bounds.maxX
        val y = bounds.margin + verticalFraction.coerceIn(0f, 1f) * bounds.availableY
        return Offset(x, y.coerceIn(bounds.margin, bounds.maxY))
    }

    fun freeOffset(horizontalFraction: Float, verticalFraction: Float, bounds: PlacementBounds): Offset = Offset(
        bounds.margin + horizontalFraction.coerceIn(0f, 1f) * bounds.availableX,
        bounds.margin + verticalFraction.coerceIn(0f, 1f) * bounds.availableY
    )

    fun edgeFraction(offsetY: Float, bounds: PlacementBounds): Float {
        if (bounds.availableY == 0f) return 0f
        return ((offsetY - bounds.margin) / bounds.availableY).coerceIn(0f, 1f)
    }

    fun freeFractions(offset: Offset, bounds: PlacementBounds): Pair<Float, Float> {
        val x = if (bounds.availableX == 0f) {
            0f
        } else {
            ((offset.x - bounds.margin) / bounds.availableX).coerceIn(0f, 1f)
        }
        val y = if (bounds.availableY == 0f) {
            0f
        } else {
            ((offset.y - bounds.margin) / bounds.availableY).coerceIn(0f, 1f)
        }
        val roundedX = (x * FRACTION_PRECISION).roundToInt() / FRACTION_PRECISION
        val roundedY = (y * FRACTION_PRECISION).roundToInt() / FRACTION_PRECISION
        return roundedX to roundedY
    }
}
