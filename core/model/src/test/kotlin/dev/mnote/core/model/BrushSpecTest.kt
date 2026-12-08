package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class BrushSpecTest {
    @Test
    fun `defaults are a valid pressure pen`() {
        val brush = BrushSpec()

        assertEquals(BrushFamilyId.PRESSURE_PEN, brush.family)
        assertTrue(brush.sizePt >= brush.epsilon)
        assertTrue(brush.epsilon > 0f)
    }

    @Test
    fun `epsilon cannot exceed the brush size`() {
        shouldThrow<IllegalArgumentException> {
            BrushSpec(sizePt = 0.05f, epsilon = 0.1f)
        }
    }

    @Test
    fun `empty stroke input is rejected`() {
        shouldThrow<IllegalArgumentException> {
            NewInkStroke(input = ByteArray(0), brush = BrushSpec())
        }
    }
}
