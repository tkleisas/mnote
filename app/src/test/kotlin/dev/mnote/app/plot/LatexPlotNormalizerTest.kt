package dev.mnote.app.plot

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class LatexPlotNormalizerTest {
    @Test
    fun `normalizes common formula constructs`() {
        assertEquals("x^2", LatexPlotNormalizer.normalize("x^2"))
        assertEquals("((x^2-1)/(x-1))", LatexPlotNormalizer.normalize("\\frac{x^2-1}{x-1}"))
        assertEquals("sqrt(x^2+1)", LatexPlotNormalizer.normalize("\\sqrt{x^2+1}"))
        assertEquals("sin(x)", LatexPlotNormalizer.normalize("\\sin\\left(x\\right)"))
        assertEquals("pi*x", LatexPlotNormalizer.normalize("\\pi \\cdot x"))
    }

    @Test
    fun `normalizes grouped powers and operator names`() {
        assertEquals("x^(2)", LatexPlotNormalizer.normalize("x^{2}"))
        assertEquals("cos(x)", LatexPlotNormalizer.normalize("\\operatorname{cos}(x)"))
    }

    @Test
    fun `rejects unsupported commands`() {
        assertFailsWith<IllegalArgumentException> {
            LatexPlotNormalizer.normalize("\\int x")
        }
        assertFailsWith<IllegalArgumentException> {
            LatexPlotNormalizer.normalize("")
        }
    }
}
