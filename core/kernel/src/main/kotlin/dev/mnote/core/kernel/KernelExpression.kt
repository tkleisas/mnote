@file:Suppress("MagicNumber", "CyclomaticComplexMethod")

package dev.mnote.core.kernel

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

sealed interface KernelExpression {
    data class Number(val value: Double) : KernelExpression {
        init {
            require(value.isFinite()) { "Expression numbers must be finite" }
        }
    }

    data class Symbol(val name: String) : KernelExpression {
        init {
            require(name.isNotBlank()) { "Expression symbol must not be blank" }
        }
    }

    data class Negate(val operand: KernelExpression) : KernelExpression

    data class Add(val terms: List<KernelExpression>) : KernelExpression {
        init {
            require(terms.size >= 2) { "Addition needs at least two terms" }
        }
    }

    data class Multiply(val factors: List<KernelExpression>) : KernelExpression {
        init {
            require(factors.size >= 2) { "Multiplication needs at least two factors" }
        }
    }

    data class Divide(val numerator: KernelExpression, val denominator: KernelExpression) : KernelExpression

    data class Power(val base: KernelExpression, val exponent: KernelExpression) : KernelExpression

    data class FunctionCall(val name: String, val arguments: List<KernelExpression>) : KernelExpression {
        init {
            require(name.isNotBlank()) { "Function name must not be blank" }
            require(arguments.isNotEmpty()) { "A function call needs at least one argument" }
        }
    }

    data class Relation(val operator: RelationOperator, val left: KernelExpression, val right: KernelExpression) :
        KernelExpression

    data class Matrix(
        val rows: List<List<KernelExpression>>,
        val delimiters: MatrixDelimiters = MatrixDelimiters.NONE
    ) : KernelExpression {
        init {
            require(rows.isNotEmpty() && rows.all { it.isNotEmpty() }) {
                "A matrix needs at least one row and one column"
            }
            require(rows.all { it.size == rows.first().size }) {
                "Matrix rows must have the same number of columns"
            }
        }
    }

    data class Piecewise(val branches: List<PiecewiseBranch>) : KernelExpression {
        init {
            require(branches.isNotEmpty()) { "A piecewise expression needs at least one branch" }
        }
    }

    data class Integral(
        val integrand: KernelExpression,
        val variable: String,
        val lower: KernelExpression? = null,
        val upper: KernelExpression? = null
    ) : KernelExpression {
        init {
            require(variable.isNotBlank()) { "Integral variable must not be blank" }
        }
    }
}

data class PiecewiseBranch(val value: KernelExpression, val condition: KernelExpression? = null)

enum class RelationOperator(val latex: String) {
    EQUAL("="),
    LESS("<"),
    GREATER(">"),
    LESS_EQUAL("\\le"),
    GREATER_EQUAL("\\ge"),
    NOT_EQUAL("\\ne")
}

enum class MatrixDelimiters(val environment: String) {
    NONE("matrix"),
    PAREN("pmatrix"),
    BRACKET("bmatrix")
}

class KernelSyntaxException(val kind: KernelErrorKind, val position: Int, message: String) :
    IllegalArgumentException(message) {
    init {
        require(kind == KernelErrorKind.INVALID_INPUT || kind == KernelErrorKind.UNSUPPORTED) {
            "Kernel syntax errors must be invalid-input or unsupported errors"
        }
        require(position >= 0) { "Kernel syntax error position must not be negative" }
    }
}

fun KernelExpression.evaluate(variables: Map<String, Double> = emptyMap()): Double? =
    evaluateExpression(this, variables)?.takeIf { it.isFinite() }

@Suppress("ReturnCount")
private fun evaluateExpression(expression: KernelExpression, variables: Map<String, Double>): Double? =
    when (expression) {
        is KernelExpression.Number -> expression.value

        is KernelExpression.Symbol -> variables[expression.name] ?: when (expression.name) {
            "pi" -> Math.PI
            "e" -> Math.E
            else -> null
        }

        is KernelExpression.Negate -> evaluateExpression(expression.operand, variables)?.let { -it }

        is KernelExpression.Add -> {
            var total = 0.0
            for (term in expression.terms) {
                total += evaluateExpression(term, variables) ?: return null
            }
            total
        }

        is KernelExpression.Multiply -> {
            var total = 1.0
            for (factor in expression.factors) {
                total *= evaluateExpression(factor, variables) ?: return null
            }
            total
        }

        is KernelExpression.Divide -> {
            val numerator = evaluateExpression(expression.numerator, variables) ?: return null
            val denominator = evaluateExpression(expression.denominator, variables) ?: return null
            if (abs(denominator) < EPSILON) null else numerator / denominator
        }

        is KernelExpression.Power -> {
            val base = evaluateExpression(expression.base, variables) ?: return null
            val exponent = evaluateExpression(expression.exponent, variables) ?: return null
            runCatching { base.pow(exponent) }.getOrNull()
        }

        is KernelExpression.FunctionCall -> evaluateFunction(expression, variables)

        is KernelExpression.Relation,
        is KernelExpression.Matrix,
        is KernelExpression.Piecewise,
        is KernelExpression.Integral -> null
    }

@Suppress("CyclomaticComplexMethod", "LongMethod", "MagicNumber", "ReturnCount")
private fun evaluateFunction(call: KernelExpression.FunctionCall, variables: Map<String, Double>): Double? {
    val values = call.arguments.map { evaluateExpression(it, variables) ?: return null }
    return runCatching {
        when (call.name.lowercase()) {
            "sin" -> sin(values[0])
            "cos" -> cos(values[0])
            "tan" -> tan(values[0])
            "asin" -> asin(values[0])
            "acos" -> acos(values[0])
            "atan" -> atan(values[0])
            "sinh" -> kotlin.math.sinh(values[0])
            "cosh" -> kotlin.math.cosh(values[0])
            "tanh" -> kotlin.math.tanh(values[0])
            "sqrt" -> if (values[0] < 0.0) null else sqrt(values[0])
            "root" -> if (values[0] == 0.0) null else values[1].pow(1.0 / values[0])
            "abs" -> abs(values[0])
            "exp" -> exp(values[0])
            "ln" -> if (values[0] <= 0.0) null else ln(values[0])
            "log" -> if (values[0] <= 0.0) null else log10(values[0])
            "floor" -> floor(values[0])
            "ceil" -> ceil(values[0])
            "round" -> round(values[0])
            "min" -> min(values[0], values[1])
            "max" -> max(values[0], values[1])
            "pow" -> values[0].pow(values[1])
            else -> null
        }
    }.getOrNull()
}

private const val EPSILON = 1e-12
