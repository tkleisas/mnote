package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class MathBlockTest {
    private val now: Instant = Instant.parse("2026-12-09T16:30:00Z")

    private fun block() = MathBlock(
        id = ItemId("math"),
        z = 0,
        x = 10f,
        y = 20f,
        width = 120f,
        height = 60f,
        latex = "x^2",
        svg = "<svg width=\"120\" height=\"60\"></svg>",
        svgWidth = 120f,
        svgHeight = 60f,
        createdAt = now
    )

    private fun newBlock() = NewMathBlock(
        x = 10f,
        y = 20f,
        width = 120f,
        height = 60f,
        latex = "x^2",
        svg = "<svg width=\"120\" height=\"60\"></svg>",
        svgWidth = 120f,
        svgHeight = 60f
    )

    @Test
    fun `math blocks retain their source geometry and cache viewport`() {
        val block = block()
        val newBlock = newBlock()
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.DOTTED,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(block)
        )

        assertEquals("x^2", block.latex)
        assertEquals(120f, block.width)
        assertEquals(block, page.mathBlocks.single())
        assertEquals(block, block.copy())
        assertEquals(newBlock.latex, newBlock.copy().latex)
    }

    @Test
    fun `derived math provenance requires a source and revision`() {
        val sourceId = ItemId("source-math")
        val result = block().copy(
            sourceMathId = sourceId,
            sourceRevision = "x^2",
            kernelOperation = "SIMPLIFY"
        )
        assertEquals(sourceId, result.sourceMathId)
        assertEquals("x^2", result.sourceRevision)
        assertEquals("SIMPLIFY", result.kernelOperation)

        shouldThrow<IllegalArgumentException> {
            block().copy(sourceRevision = "x^2")
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(sourceMathId = sourceId, sourceRevision = " ")
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(kernelOperation = " ")
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(sourceMathId = sourceId)
        }
    }

    @Test
    fun `stored math blocks reject blank or non-positive data`() {
        shouldThrow<IllegalArgumentException> {
            block().copy(latex = " ")
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(svg = "")
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(width = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(height = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(svgWidth = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            block().copy(svgHeight = 0f)
        }
    }

    @Test
    fun `new math blocks reject blank or non-positive data`() {
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(latex = " ")
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(svg = " ")
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(width = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(height = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(svgWidth = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            newBlock().copy(svgHeight = 0f)
        }
        assertTrue(newBlock().width > 0f)
    }
}
