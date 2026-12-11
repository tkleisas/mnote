package dev.mnote.app.plot

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.Test

class PlotExpressionTest {
    @Test
    fun `evaluates arithmetic and variables`() {
        val expression = PlotExpression.parse("2*x + y^2 - 1")

        assertEquals(12.0, expression.evaluate(2.0, 3.0)!!, 0.0001)
        assertEquals(0.5, PlotExpression.parse("1/2").evaluate(0.0)!!, 0.0001)
        assertEquals(-4.0, PlotExpression.parse("-2^2").evaluate(0.0)!!, 0.0001)
    }

    @Test
    fun `evaluates functions and constants`() {
        assertEquals(0.0, PlotExpression.parse("sin(pi)").evaluate(0.0)!!, 0.0001)
        assertEquals(2.0, PlotExpression.parse("sqrt(4)").evaluate(0.0)!!, 0.0001)
        assertEquals(3.0, PlotExpression.parse("max(1,3)").evaluate(0.0)!!, 0.0001)
        assertEquals(8.0, PlotExpression.parse("pow(2,3)").evaluate(0.0)!!, 0.0001)
    }

    @Test
    fun `invalid or undefined samples return null`() {
        assertNull(PlotExpression.parse("1/0").evaluate(0.0))
        assertNull(PlotExpression.parse("sqrt(-1)").evaluate(0.0))
        assertNull(PlotExpression.parse("ln(0)").evaluate(0.0))
    }

    @Test
    fun `rejects malformed expressions`() {
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("") }
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("2*") }
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("unknown(1)") }
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("min(1)") }
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("(1+2") }
        assertFailsWith<IllegalArgumentException> { PlotExpression.parse("1".repeat(600)) }
    }
}
