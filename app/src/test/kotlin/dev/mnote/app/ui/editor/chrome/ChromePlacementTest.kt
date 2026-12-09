package dev.mnote.app.ui.editor.chrome

import androidx.compose.ui.geometry.Offset
import dev.mnote.app.settings.PaletteSide
import kotlin.test.assertEquals
import org.junit.Test

class ChromePlacementTest {
    private val bounds = PlacementBounds(
        itemWidth = 200f,
        itemHeight = 100f,
        boundsWidth = 1_000f,
        boundsHeight = 800f,
        margin = 10f
    )

    @Test
    fun `clamps an item inside the bounds and margin`() {
        val clamped = ChromePlacement.clampOffset(Offset(-20f, 900f), bounds)

        assertEquals(10f, clamped.x)
        assertEquals(690f, clamped.y)
    }

    @Test
    fun `leaves an offset inside the bounds unchanged`() {
        val offset = Offset(500f, 400f)

        assertEquals(offset, ChromePlacement.clampOffset(offset, bounds))
    }

    @Test
    fun `snaps to the nearest side`() {
        assertEquals(PaletteSide.LEFT, ChromePlacement.snapSide(400f, 1_000f))
        assertEquals(PaletteSide.RIGHT, ChromePlacement.snapSide(600f, 1_000f))
    }

    @Test
    fun `edge offsets hug the selected side`() {
        val left = ChromePlacement.edgeOffset(PaletteSide.LEFT, 0.5f, bounds)
        val right = ChromePlacement.edgeOffset(PaletteSide.RIGHT, 0.5f, bounds)

        assertEquals(10f, left.x)
        assertEquals(790f, right.x)
        assertEquals(350f, left.y, 0.01f)
    }

    @Test
    fun `edge fraction round-trips`() {
        val fraction = ChromePlacement.edgeFraction(offsetY = 350f, bounds = bounds)

        assertEquals(0.5f, fraction, 0.0001f)
    }

    @Test
    fun `edge fraction clamps beyond the ends`() {
        assertEquals(0f, ChromePlacement.edgeFraction(-100f, bounds))
        assertEquals(1f, ChromePlacement.edgeFraction(1_000f, bounds))
    }

    @Test
    fun `free offsets map fractions into the available area`() {
        val offset = ChromePlacement.freeOffset(
            horizontalFraction = 0.25f,
            verticalFraction = 0.5f,
            bounds = bounds
        )

        assertEquals(205f, offset.x, 0.01f)
        assertEquals(350f, offset.y, 0.01f)
    }

    @Test
    fun `free fractions round-trip and clamp`() {
        val roundTrip = ChromePlacement.freeFractions(Offset(205f, 350f), bounds)
        val clamped = ChromePlacement.freeFractions(Offset(-500f, 5_000f), bounds)

        assertEquals(0.25f, roundTrip.first, 0.001f)
        assertEquals(0.5f, roundTrip.second, 0.001f)
        assertEquals(0f, clamped.first)
        assertEquals(1f, clamped.second)
    }
}
