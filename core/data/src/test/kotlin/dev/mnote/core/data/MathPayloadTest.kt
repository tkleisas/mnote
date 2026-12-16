package dev.mnote.core.data

import dev.mnote.core.model.NewMathBlock
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class MathPayloadTest {
    @Test
    fun `math payload round-trips source and cached svg`() {
        val block = NewMathBlock(
            x = 5f,
            y = 10f,
            width = 200f,
            height = 80f,
            latex = "\\frac{a}{b}",
            svg = "<svg width=\"200\" height=\"80\"></svg>",
            svgWidth = 200f,
            svgHeight = 80f,
            sourceMathId = dev.mnote.core.model.ItemId("source-math"),
            sourceRevision = "x^2",
            kernelOperation = "SIMPLIFY"
        )

        val decoded = MathPayloadCodec.decode(MathPayloadCodec.encode(block)).block

        assertEquals(block.latex, decoded.latex)
        assertEquals(block.svg, decoded.svg)
        assertEquals(block.x, decoded.x)
        assertEquals(block.width, decoded.width)
        assertEquals(block.sourceMathId, decoded.sourceMathId)
        assertEquals(block.sourceRevision, decoded.sourceRevision)
        assertEquals(block.kernelOperation, decoded.kernelOperation)
    }
}
