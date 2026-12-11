@file:Suppress(
    "CyclomaticComplexMethod",
    "ReturnCount",
    "TooGenericExceptionCaught",
    "TooManyFunctions"
)

package dev.mnote.app.plot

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

/**
 * Small, deterministic evaluator for plot expressions. It is deliberately not a
 * general math kernel: only arithmetic, x/y variables, constants, and a fixed
 * function set are accepted.
 */
class PlotExpression private constructor(private val root: Node) {
    fun evaluate(x: Double, y: Double = 0.0): Double? {
        val value = root.evaluate(x, y)
        return value?.takeIf { it.isFinite() }
    }

    private sealed interface Node {
        fun evaluate(x: Double, y: Double): Double?
    }

    private data class NumberNode(val value: Double) : Node {
        override fun evaluate(x: Double, y: Double): Double = value
    }

    private data class VariableNode(val name: String) : Node {
        override fun evaluate(x: Double, y: Double): Double? = when (name) {
            "x" -> x
            "y" -> y
            "pi" -> Math.PI
            "e" -> Math.E
            else -> null
        }
    }

    private data class UnaryNode(val operator: Char, val child: Node) : Node {
        override fun evaluate(x: Double, y: Double): Double? {
            val value = child.evaluate(x, y) ?: return null
            return if (operator == '-') -value else value
        }
    }

    private data class BinaryNode(val operator: Char, val left: Node, val right: Node) : Node {
        override fun evaluate(x: Double, y: Double): Double? {
            val first = left.evaluate(x, y) ?: return null
            val second = right.evaluate(x, y) ?: return null
            return when (operator) {
                '+' -> first + second
                '-' -> first - second
                '*' -> first * second
                '/' -> if (abs(second) < EPSILON) null else first / second
                '^' -> runCatching { first.pow(second) }.getOrNull()
                else -> null
            }
        }
    }

    private data class FunctionNode(val name: String, val arguments: List<Node>) : Node {
        override fun evaluate(x: Double, y: Double): Double? {
            val values = arguments.map { it.evaluate(x, y) ?: return null }
            return when (name) {
                "sin" -> sin(values[0])
                "cos" -> cos(values[0])
                "tan" -> tan(values[0])
                "asin" -> asin(values[0])
                "acos" -> acos(values[0])
                "atan" -> atan(values[0])
                "sqrt" -> if (values[0] < 0.0) null else sqrt(values[0])
                "abs" -> abs(values[0])
                "exp" -> exp(values[0])
                "ln" -> if (values[0] <= 0.0) null else ln(values[0])
                "log" -> if (values[0] <= 0.0) null else log10(values[0])
                "floor" -> floor(values[0])
                "ceil" -> ceil(values[0])
                "round" -> round(values[0])
                "min" -> min(values[0], values[1])
                "max" -> max(values[0], values[1])
                "pow" -> runCatching { values[0].pow(values[1]) }.getOrNull()
                else -> null
            }
        }
    }

    private class Parser(private val source: String) {
        private var index = 0

        fun parse(): Node {
            val result = expression()
            skipSpaces()
            require(index == source.length) { "Unexpected token at position $index" }
            return result
        }

        private fun expression(): Node {
            var left = term()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '+' -> {
                        index++
                        left = BinaryNode('+', left, term())
                    }

                    '-' -> {
                        index++
                        left = BinaryNode('-', left, term())
                    }

                    else -> return left
                }
            }
        }

        private fun term(): Node {
            var left = unary()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '*' -> {
                        index++
                        left = BinaryNode('*', left, unary())
                    }

                    '/' -> {
                        index++
                        left = BinaryNode('/', left, unary())
                    }

                    else -> return left
                }
            }
        }

        private fun unary(): Node {
            skipSpaces()
            return when (peek()) {
                '+' -> {
                    index++
                    UnaryNode('+', unary())
                }

                '-' -> {
                    index++
                    UnaryNode('-', unary())
                }

                else -> power()
            }
        }

        private fun power(): Node {
            val left = primary()
            skipSpaces()
            if (peek() == '^') {
                index++
                return BinaryNode('^', left, unary())
            }
            return left
        }

        private fun primary(): Node {
            skipSpaces()
            return when {
                peek() == '(' -> {
                    index++
                    val value = expression()
                    skipSpaces()
                    require(peek() == ')') { "Missing closing parenthesis" }
                    index++
                    value
                }

                peek().isDigit() || peek() == '.' -> number()

                peek().isLetter() -> identifier()

                else -> error("Unexpected token at position $index")
            }
        }

        private fun number(): Node {
            val start = index
            while (peek().isDigit() || peek() == '.') index++
            if (peek() == 'e' || peek() == 'E') {
                index++
                if (peek() == '+' || peek() == '-') index++
                while (peek().isDigit()) index++
            }
            val value = source.substring(start, index).toDoubleOrNull()
                ?: error("Invalid number")
            return NumberNode(value)
        }

        private fun identifier(): Node {
            val start = index
            while (peek().isLetter() || peek() == '_') index++
            val name = source.substring(start, index).lowercase()
            skipSpaces()
            if (peek() != '(') return VariableNode(name)
            index++
            val arguments = mutableListOf<Node>()
            skipSpaces()
            if (peek() != ')') {
                arguments += expression()
                while (true) {
                    skipSpaces()
                    if (peek() != ',') break
                    index++
                    arguments += expression()
                }
            }
            skipSpaces()
            require(peek() == ')') { "Missing closing parenthesis" }
            index++
            val expected = ARGUMENT_COUNTS[name] ?: error("Unknown function $name")
            require(arguments.size == expected) {
                "$name expects $expected argument(s)"
            }
            return FunctionNode(name, arguments)
        }

        private fun skipSpaces() {
            while (index < source.length && source[index].isWhitespace()) index++
        }

        private fun peek(): Char = if (index < source.length) source[index] else '\u0000'
    }

    companion object {
        private const val EPSILON = 1e-12
        private const val MAX_SOURCE_LENGTH = 512
        private val ARGUMENT_COUNTS = mapOf(
            "sin" to 1,
            "cos" to 1,
            "tan" to 1,
            "asin" to 1,
            "acos" to 1,
            "atan" to 1,
            "sqrt" to 1,
            "abs" to 1,
            "exp" to 1,
            "ln" to 1,
            "log" to 1,
            "floor" to 1,
            "ceil" to 1,
            "round" to 1,
            "min" to 2,
            "max" to 2,
            "pow" to 2
        )

        fun parse(source: String): PlotExpression {
            val trimmed = source.trim()
            require(trimmed.isNotEmpty()) { "Expression must not be empty" }
            require(trimmed.length <= MAX_SOURCE_LENGTH) {
                "Expression is too long"
            }
            return try {
                PlotExpression(Parser(trimmed).parse())
            } catch (error: IllegalArgumentException) {
                throw error
            } catch (error: RuntimeException) {
                throw IllegalArgumentException(
                    error.message ?: "Invalid plot expression",
                    error
                )
            }
        }
    }
}
