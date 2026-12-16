@file:Suppress("MagicNumber")

package dev.mnote.core.kernel

import kotlin.math.abs
import kotlin.math.floor

@Suppress("TooManyFunctions")
object KernelLatexRenderer {
    fun render(expression: KernelExpression): String = renderInternal(expression)

    private fun renderInternal(expression: KernelExpression): String = when (expression) {
        is KernelExpression.Number -> formatNumber(expression.value)

        is KernelExpression.Symbol -> renderSymbol(expression.name)

        is KernelExpression.Negate -> "-${renderNegated(expression.operand)}"

        is KernelExpression.Add -> renderAdd(expression)

        is KernelExpression.Multiply -> renderMultiply(expression.factors)

        is KernelExpression.Divide -> "\\frac{${renderInternal(expression.numerator)}}" +
            "{${renderInternal(expression.denominator)}}"

        is KernelExpression.Power -> renderPower(expression)

        is KernelExpression.FunctionCall -> renderFunction(expression)

        is KernelExpression.Relation -> renderRelation(expression)

        is KernelExpression.Matrix -> renderMatrix(expression)

        is KernelExpression.Piecewise -> renderPiecewise(expression)

        is KernelExpression.Integral -> renderIntegral(expression)
    }

    private fun renderAdd(expression: KernelExpression.Add): String = buildString {
        expression.terms.forEachIndexed { index, term ->
            if (index == 0) {
                if (term is KernelExpression.Negate) {
                    append('-')
                    append(renderNegated(term.operand))
                } else {
                    append(renderAtPrecedence(term, PRECEDENCE_ADD))
                }
            } else if (term is KernelExpression.Negate) {
                append('-')
                append(renderNegated(term.operand))
            } else {
                append('+')
                append(renderAtPrecedence(term, PRECEDENCE_ADD))
            }
        }
    }

    private fun renderMultiply(rawFactors: List<KernelExpression>): String {
        val factors = flattenMultiply(rawFactors)
        return factors.joinToString(" \\cdot ") { factor ->
            renderAtPrecedence(factor, PRECEDENCE_NEGATE)
        }
    }

    private fun flattenMultiply(factors: List<KernelExpression>): List<KernelExpression> = buildList {
        factors.forEach { factor ->
            if (factor is KernelExpression.Multiply) {
                addAll(flattenMultiply(factor.factors))
            } else {
                add(factor)
            }
        }
    }

    private fun renderPower(expression: KernelExpression.Power): String {
        val base = if (precedence(expression.base) <= PRECEDENCE_POWER) {
            "(${renderInternal(expression.base)})"
        } else {
            renderInternal(expression.base)
        }
        return "$base^{${renderInternal(expression.exponent)}}"
    }

    private fun renderRelation(expression: KernelExpression.Relation): String {
        val left = if (precedence(expression.left) <= PRECEDENCE_RELATION) {
            "(${renderInternal(expression.left)})"
        } else {
            renderInternal(expression.left)
        }
        val right = if (precedence(expression.right) <= PRECEDENCE_RELATION) {
            "(${renderInternal(expression.right)})"
        } else {
            renderInternal(expression.right)
        }
        return "$left ${expression.operator.latex} $right"
    }

    private fun renderNegated(operand: KernelExpression): String = when (operand) {
        is KernelExpression.Add,
        is KernelExpression.Relation,
        is KernelExpression.Multiply,
        is KernelExpression.Negate -> "(${renderInternal(operand)})"

        else -> renderInternal(operand)
    }

    private fun renderAtPrecedence(expression: KernelExpression, minimum: Int): String =
        if (precedence(expression) < minimum) {
            "(${renderInternal(expression)})"
        } else {
            renderInternal(expression)
        }

    private fun renderFunction(call: KernelExpression.FunctionCall): String {
        val name = call.name.lowercase()
        return when {
            name == "sqrt" && call.arguments.size == 1 ->
                "\\sqrt{${renderInternal(call.arguments[0])}}"

            name == "root" && call.arguments.size == 2 ->
                "\\sqrt[${renderInternal(call.arguments[0])}]" +
                    "{${renderInternal(call.arguments[1])}}"

            name in FUNCTION_COMMAND_NAMES -> {
                val command = FUNCTION_COMMAND_NAMES.getValue(name)
                val arguments = call.arguments.joinToString(", ") { renderInternal(it) }
                "\\$command($arguments)"
            }

            else -> {
                val arguments = call.arguments.joinToString(", ") { renderInternal(it) }
                "\\operatorname{${call.name}}($arguments)"
            }
        }
    }

    private fun renderMatrix(matrix: KernelExpression.Matrix): String {
        val environment = matrix.delimiters.environment
        val rows = matrix.rows.joinToString(" \\\\ ") { row ->
            row.joinToString(" & ") { renderInternal(it) }
        }
        return "\\begin{$environment} $rows \\end{$environment}"
    }

    private fun renderPiecewise(piecewise: KernelExpression.Piecewise): String {
        val branches = piecewise.branches.joinToString(" \\\\ ") { branch ->
            if (branch.condition == null) {
                renderInternal(branch.value)
            } else {
                "${renderInternal(branch.value)} & ${renderInternal(branch.condition)}"
            }
        }
        return "\\begin{cases} $branches \\end{cases}"
    }

    private fun renderIntegral(integral: KernelExpression.Integral): String = buildString {
        append("\\int")
        integral.lower?.let { append("_{${renderInternal(it)}}") }
        integral.upper?.let { append("^{${renderInternal(it)}}") }
        append(' ')
        append(renderInternal(integral.integrand))
        append(" \\, d")
        append(renderSymbol(integral.variable))
    }

    private fun renderSymbol(name: String): String = if (name in KernelLatexParser.greekNames) "\\$name" else name

    @Suppress("ReturnCount")
    private fun formatNumber(value: Double): String {
        if (value == 0.0) return "0"
        if (abs(value) < 1e15 && value == floor(value)) return value.toLong().toString()
        return value.toString()
    }

    private fun precedence(expression: KernelExpression): Int = when (expression) {
        is KernelExpression.Relation -> PRECEDENCE_RELATION

        is KernelExpression.Add -> PRECEDENCE_ADD

        is KernelExpression.Multiply,
        is KernelExpression.Divide -> PRECEDENCE_MULTIPLY

        is KernelExpression.Negate -> PRECEDENCE_NEGATE

        is KernelExpression.Power -> PRECEDENCE_POWER

        is KernelExpression.Number,
        is KernelExpression.Symbol,
        is KernelExpression.FunctionCall,
        is KernelExpression.Matrix,
        is KernelExpression.Piecewise,
        is KernelExpression.Integral -> PRECEDENCE_ATOM
    }

    private const val PRECEDENCE_RELATION = 1
    private const val PRECEDENCE_ADD = 2
    private const val PRECEDENCE_MULTIPLY = 3
    private const val PRECEDENCE_NEGATE = 4
    private const val PRECEDENCE_POWER = 5
    private const val PRECEDENCE_ATOM = 6

    private val FUNCTION_COMMAND_NAMES = mapOf(
        "sin" to "sin",
        "cos" to "cos",
        "tan" to "tan",
        "asin" to "arcsin",
        "acos" to "arccos",
        "atan" to "arctan",
        "sinh" to "sinh",
        "cosh" to "cosh",
        "tanh" to "tanh",
        "ln" to "ln",
        "log" to "log",
        "exp" to "exp",
        "min" to "min",
        "max" to "max"
    )
}
