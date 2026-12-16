package dev.mnote.core.kernel

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class KernelLatexRoundTripTest {
    @Test
    fun `round trips arithmetic precedence and implicit multiplication`() {
        val cases = listOf(
            "2x + y^2 - 1",
            "-2^2",
            "(-2)^2",
            "\\frac{x+1}{x-1}",
            "x y z",
            "2\\pi",
            "\\sin(x)\\cos(x)",
            "\\sqrt[3]{x+1}",
            "\\sin^2(x)" to KernelErrorKind.UNSUPPORTED
        )
        cases.forEach { case ->
            if (case is Pair<*, *>) {
                val error = assertFailsWith<KernelSyntaxException> {
                    KernelLatexParser.parse(case.first as String)
                }
                assertEquals(case.second, error.kind)
            } else {
                assertRoundTrip(case as String)
            }
        }
    }

    @Test
    fun `parses expected expression shapes`() {
        assertEquals(
            KernelExpression.Multiply(
                listOf(
                    KernelExpression.Number(2.0),
                    KernelExpression.Symbol("x")
                )
            ),
            KernelLatexParser.parse("2x")
        )
        assertEquals(
            KernelExpression.Power(
                KernelExpression.Number(2.0),
                KernelExpression.Number(2.0)
            ).let { KernelExpression.Negate(it) },
            KernelLatexParser.parse("-2^2")
        )
        assertEquals(
            KernelExpression.Divide(
                KernelExpression.Number(1.0),
                KernelExpression.Number(2.0)
            ),
            KernelLatexParser.parse("1/2")
        )
        assertEquals(
            KernelExpression.FunctionCall(
                "root",
                listOf(KernelExpression.Number(3.0), KernelExpression.Number(8.0))
            ),
            KernelLatexParser.parse("\\sqrt[3]{8}")
        )
        assertEquals(
            KernelExpression.FunctionCall(
                "asin",
                listOf(KernelExpression.Symbol("x"))
            ),
            KernelLatexParser.parse("\\arcsin(x)")
        )
        assertEquals(
            KernelExpression.FunctionCall(
                "sin",
                listOf(KernelExpression.Symbol("x"))
            ),
            KernelLatexParser.parse("\\sin x")
        )
        assertEquals(
            KernelExpression.FunctionCall(
                "foo",
                listOf(KernelExpression.Symbol("x"))
            ),
            KernelLatexParser.parse("\\operatorname{foo}(x)")
        )
        assertEquals(
            KernelExpression.FunctionCall("abs", listOf(KernelExpression.Symbol("x"))),
            KernelLatexParser.parse("\\abs{x}")
        )
    }

    @Test
    fun `round trips Greek relations matrices piecewise and integrals`() {
        listOf(
            "\\alpha + \\beta",
            "2\\pi",
            "x^2-4=0",
            "x < 1",
            "x > 1",
            "x \\le 1",
            "x \\leq 2",
            "x \\ge 0",
            "x \\geq 1",
            "x \\ne 1",
            "x \\neq 2",
            "\\begin{pmatrix}1 & 2 \\\\ 3 & 4\\end{pmatrix}",
            "\\begin{bmatrix}x & 0 \\\\ 0 & y\\end{bmatrix}",
            "\\begin{matrix}a & b \\\\ c & d\\end{matrix}",
            "\\begin{cases} x & x \\ge 0 \\\\ -x & x < 0 \\end{cases}",
            "\\begin{cases} x+y=1 \\\\ x-y=3 \\end{cases}",
            "\\int_{0}^{1} x^2 \\, dx",
            "\\int x \\, d\\theta",
            "\\int\\limits".let { "\\int x \\, \\mathrm{d}x" }
        ).forEach(::assertRoundTrip)
        assertEquals(
            KernelExpression.Piecewise(
                listOf(
                    PiecewiseBranch(
                        KernelExpression.Symbol("x"),
                        KernelExpression.Relation(
                            RelationOperator.GREATER_EQUAL,
                            KernelExpression.Symbol("x"),
                            KernelExpression.Number(0.0)
                        )
                    )
                )
            ),
            KernelLatexParser.parse("\\begin{cases} x & x \\ge 0 \\end{cases}")
        )
    }

    @Suppress("LongMethod")
    @Test
    fun `renders canonical forms and special functions`() {
        val expressions = listOf(
            KernelExpression.Number(0.0),
            KernelExpression.Number(2.5),
            KernelExpression.Symbol("pi"),
            KernelExpression.Negate(
                KernelExpression.Add(
                    listOf(KernelExpression.Number(1.0), KernelExpression.Symbol("x"))
                )
            ),
            KernelExpression.Power(
                KernelExpression.Add(
                    listOf(KernelExpression.Number(1.0), KernelExpression.Symbol("x"))
                ),
                KernelExpression.Number(2.0)
            ),
            KernelExpression.FunctionCall(
                "sqrt",
                listOf(KernelExpression.Symbol("x"))
            ),
            KernelExpression.FunctionCall(
                "root",
                listOf(KernelExpression.Number(3.0), KernelExpression.Symbol("x"))
            ),
            KernelExpression.FunctionCall(
                "acos",
                listOf(KernelExpression.Symbol("x"))
            ),
            KernelExpression.FunctionCall(
                "min",
                listOf(KernelExpression.Number(1.0), KernelExpression.Number(2.0))
            ),
            KernelExpression.FunctionCall(
                "pow",
                listOf(KernelExpression.Number(2.0), KernelExpression.Number(3.0))
            ),
            KernelExpression.Relation(
                RelationOperator.NOT_EQUAL,
                KernelExpression.Relation(
                    RelationOperator.EQUAL,
                    KernelExpression.Symbol("x"),
                    KernelExpression.Number(1.0)
                ),
                KernelExpression.Number(2.0)
            ),
            KernelExpression.Integral(
                KernelExpression.Multiply(
                    listOf(KernelExpression.Number(2.0), KernelExpression.Symbol("x"))
                ),
                "x",
                KernelExpression.Number(0.0),
                KernelExpression.Number(1.0)
            )
        )
        expressions.forEach { expression ->
            val rendered = KernelLatexRenderer.render(expression)
            assertEquals(expression, KernelLatexParser.parse(rendered), "rendered=$rendered")
        }
        assertEquals(
            "\\frac{1}{2}",
            KernelLatexRenderer.render(
                KernelExpression.Divide(
                    KernelExpression.Number(1.0),
                    KernelExpression.Number(2.0)
                )
            )
        )
        assertEquals(
            "\\sin(x)",
            KernelLatexRenderer.render(
                KernelExpression.FunctionCall("sin", listOf(KernelExpression.Symbol("x")))
            )
        )
        assertEquals(
            "\\arcsin(x)",
            KernelLatexRenderer.render(
                KernelExpression.FunctionCall("asin", listOf(KernelExpression.Symbol("x")))
            )
        )
    }

    @Test
    fun `rejects malformed syntax as invalid input`() {
        listOf(
            "",
            "   ",
            "x +",
            "\\frac{x}{",
            "(x+1",
            "x^",
            "\\sqrt{",
            "{}",
            "\\frac{x}",
            "\\sin()",
            "\\sin(x, y)",
            "\\sin",
            "\\",
            "x = y = z",
            "\\begin{pmatrix}1 & 2 \\\\ 3\\end{pmatrix}",
            "\\begin{pmatrix}\\end{pmatrix}",
            "\\begin{cases}\\end{cases}",
            "\\begin{cases} x & x \\ge 0",
            "\\int x \\, dx +",
            "\\int x^2 dx",
            "\\int x \\, \\mathrm{y}x",
            "\\int x \\, d\\foo",
            "\\int x \\, d",
            "\\begin{matrix}1 & 2 \\end{bmatrix}",
            "1..2",
            "\\sqrt[x{y}"
        ).forEach { latex ->
            val error = assertFailsWith<KernelSyntaxException>("latex=$latex") {
                KernelLatexParser.parse(latex)
            }
            assertEquals(
                KernelErrorKind.INVALID_INPUT,
                error.kind,
                "latex=$latex message=${error.message}"
            )
        }
    }

    @Test
    fun `rejects unsupported constructs explicitly`() {
        listOf(
            "\\lim_{x \\to 0} x",
            "\\sum_{i=1}^{n} i",
            "\\begin{align} x &= 1 \\end{align}",
            "\\foo{x}",
            "x_1 + y_1",
            "\\operatorname{123}(x)",
            "\\operatorname{foo-bar}(x)"
        ).forEach { latex ->
            val error = assertFailsWith<KernelSyntaxException>("latex=$latex") {
                KernelLatexParser.parse(latex)
            }
            assertEquals(
                KernelErrorKind.UNSUPPORTED,
                error.kind,
                "latex=$latex message=${error.message}"
            )
        }
    }

    @Test
    fun `syntax exception only accepts syntax error kinds`() {
        assertEquals(
            KernelErrorKind.INVALID_INPUT,
            KernelSyntaxException(KernelErrorKind.INVALID_INPUT, 0, "bad").kind
        )
        assertFailsWith<IllegalArgumentException> {
            KernelSyntaxException(KernelErrorKind.TIMEOUT, 0, "bad")
        }
        assertFailsWith<IllegalArgumentException> {
            KernelSyntaxException(KernelErrorKind.INVALID_INPUT, -1, "bad")
        }
    }

    @Test
    fun `expression evaluation handles arithmetic functions and undefined values`() {
        val variables = mapOf("x" to 2.0, "y" to 3.0)
        assertEquals(
            12.0,
            KernelLatexParser.parse("2*x + y^2 - 1").evaluate(variables)!!
        )
        assertEquals(0.5, KernelLatexParser.parse("1/2").evaluate()!!)
        assertNull(KernelLatexParser.parse("1/0").evaluate())
        assertNull(KernelLatexParser.parse("x + unknown").evaluate(variables))
        assertNull(KernelLatexParser.parse("unknown(1)").evaluate())
        assertNull(KernelLatexParser.parse("\\sqrt{-1}").evaluate())
        assertNull(KernelLatexParser.parse("\\ln(0)").evaluate())
        assertNull(KernelLatexParser.parse("\\log(-1)").evaluate())
        assertNull(KernelLatexParser.parse("\\sqrt[0]{8}").evaluate())
        assertNull(KernelLatexParser.parse("(-1)^0.5").evaluate())

        val expected = mapOf(
            "\\sin(0)" to 0.0,
            "\\cos(0)" to 1.0,
            "\\tan(0)" to 0.0,
            "\\arcsin(0)" to 0.0,
            "\\arccos(1)" to 0.0,
            "\\arctan(0)" to 0.0,
            "\\sinh(0)" to 0.0,
            "\\cosh(0)" to 1.0,
            "\\tanh(0)" to 0.0,
            "\\sqrt{9}" to 3.0,
            "\\sqrt[3]{8}" to 2.0,
            "\\sqrt[4]{16}" to 2.0,
            "\\operatorname{abs}(-2)" to 2.0,
            "\\exp(0)" to 1.0,
            "\\ln(1)" to 0.0,
            "\\log(100)" to 2.0,
            "\\operatorname{floor}(1.9)" to 1.0,
            "\\operatorname{ceil}(1.1)" to 2.0,
            "\\operatorname{round}(1.6)" to 2.0,
            "\\min(1, 3)" to 1.0,
            "\\max(1, 3)" to 3.0,
            "\\operatorname{pow}(2, 3)" to 8.0,
            "\\frac{\\pi}{2}" to Math.PI / 2.0,
            "e" to Math.E
        )
        expected.forEach { (latex, value) ->
            assertEquals(value, KernelLatexParser.parse(latex).evaluate()!!, 1e-9, latex)
        }
        assertNull(KernelLatexParser.parse("x = 1").evaluate())
        assertNull(KernelLatexParser.parse("\\begin{pmatrix}1\\end{pmatrix}").evaluate())
        assertNull(KernelLatexParser.parse("\\begin{cases}x\\end{cases}").evaluate())
        assertNull(KernelLatexParser.parse("\\int x \\, dx").evaluate())
    }

    private fun assertRoundTrip(latex: String) {
        val parsed = KernelLatexParser.parse(latex)
        val rendered = KernelLatexRenderer.render(parsed)
        assertEquals(parsed, KernelLatexParser.parse(rendered), "rendered=$rendered")
    }
}
