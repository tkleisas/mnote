package dev.mnote.core.data

import dev.mnote.core.model.BrushFamilyId
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class InkPayloadCodecTest {
    @Test
    fun `ink payload round-trips input and brush metadata`() {
        val stroke = NewInkStroke(
            input = byteArrayOf(1, 2, 3, 4, 5),
            brush = BrushSpec(
                colorArgb = 0xFF123456.toInt(),
                sizePt = 3.25f,
                epsilon = 0.05f,
                family = BrushFamilyId.PRESSURE_PEN
            )
        )

        val decoded = InkPayloadCodec.decode(InkPayloadCodec.encode(stroke))

        assertContentEquals(stroke.input, decoded.input)
        assertEquals(stroke.brush, decoded.brush)
    }
}
