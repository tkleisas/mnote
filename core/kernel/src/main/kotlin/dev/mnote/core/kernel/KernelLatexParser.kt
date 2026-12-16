@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LoopWithTooManyJumpStatements",
    "MagicNumber",
    "ReturnCount",
    "TooManyFunctions"
)

package dev.mnote.core.kernel

object KernelLatexParser {
    fun parse(latex: String): KernelExpression {
        if (latex.isBlank()) {
            throw KernelSyntaxException(
                KernelErrorKind.INVALID_INPUT,
                0,
                "Expression must not be empty"
            )
        }
        return Parser(latex).parse()
    }

    internal val greekNames: Set<String> = setOf(
        "alpha",
        "beta",
        "gamma",
        "delta",
        "epsilon",
        "varepsilon",
        "zeta",
        "eta",
        "theta",
        "vartheta",
        "iota",
        "kappa",
        "lambda",
        "mu",
        "nu",
        "xi",
        "pi",
        "rho",
        "sigma",
        "tau",
        "upsilon",
        "phi",
        "varphi",
        "chi",
        "psi",
        "omega",
        "Gamma",
        "Delta",
        "Theta",
        "Lambda",
        "Xi",
        "Pi",
        "Sigma",
        "Phi",
        "Psi",
        "Omega"
    )
}

private class Parser(private val source: String) {
    private var index = 0
    private var stopAtDifferential = false

    fun parse(): KernelExpression {
        skipSpaces()
        if (index >= source.length) invalid("Expression must not be empty")
        val expression = parseRelation()
        skipSpaces()
        if (index != source.length) {
            if (source[index] == '_') unsupported("Subscripts are not supported")
            invalid("Unexpected token '${source[index]}' at position $index")
        }
        return expression
    }

    private fun parseRelation(): KernelExpression {
        val left = parseAdditive()
        skipSpaces()
        val match = relationAt(index) ?: return left
        index = match.second
        val right = parseAdditive()
        skipSpaces()
        if (relationAt(index) != null) invalid("Chained relations are not supported")
        return KernelExpression.Relation(match.first, left, right)
    }

    private fun parseAdditive(): KernelExpression {
        val terms = mutableListOf(parseMultiplicative())
        while (true) {
            skipSpaces()
            if (stopAtDifferential && source.startsWith("\\,", index)) break
            when (peek()) {
                '+' -> {
                    index++
                    terms += parseMultiplicative()
                }

                '-' -> {
                    index++
                    terms += KernelExpression.Negate(parseMultiplicative())
                }

                else -> break
            }
        }
        return if (terms.size == 1) terms.first() else KernelExpression.Add(terms)
    }

    private fun parseMultiplicative(): KernelExpression {
        var result = parseUnary()
        while (true) {
            skipSpaces()
            if (stopAtDifferential && source.startsWith("\\,", index)) break
            when {
                peek() == '*' -> {
                    index++
                    result = multiply(result, parseUnary())
                }

                peek() == '/' -> {
                    index++
                    result = KernelExpression.Divide(result, parseUnary())
                }

                consumeCommand("cdot", "times") -> result = multiply(result, parseUnary())

                startsImplicitFactor() -> result = multiply(result, parseUnary())

                else -> break
            }
        }
        return result
    }

    private fun multiply(left: KernelExpression, right: KernelExpression): KernelExpression {
        val factors = buildList {
            if (left is KernelExpression.Multiply) addAll(left.factors) else add(left)
            if (right is KernelExpression.Multiply) addAll(right.factors) else add(right)
        }
        return KernelExpression.Multiply(factors)
    }

    private fun parseUnary(): KernelExpression {
        skipSpaces()
        return when (peek()) {
            '+' -> {
                index++
                parseUnary()
            }

            '-' -> {
                index++
                KernelExpression.Negate(parseUnary())
            }

            else -> parsePower()
        }
    }

    private fun parsePower(): KernelExpression {
        val base = parsePrimary()
        skipSpaces()
        if (peek() != '^') return base
        index++
        return KernelExpression.Power(base, parseUnary())
    }

    private fun parsePrimary(): KernelExpression {
        skipSpaces()
        if (index >= source.length) invalid("Unexpected end of expression")
        val ch = source[index]
        return when {
            ch == '(' -> {
                index++
                val value = parseRelation()
                skipSpaces()
                expect(')', "Missing closing parenthesis")
                value
            }

            ch == '{' -> parseGroup()

            ch.isDigit() || (ch == '.' && index + 1 < source.length && source[index + 1].isDigit()) ->
                parseNumber()

            ch.isLetter() -> {
                index++
                KernelExpression.Symbol(ch.toString())
            }

            ch == '\\' -> parseCommand()

            ch == '_' -> unsupported("Subscripts are not supported")

            else -> invalid("Unexpected token '$ch' at position $index")
        }
    }

    private fun parseCommand(): KernelExpression {
        val start = index
        val name = readCommandName()
        if (name.isEmpty()) invalid("Invalid backslash command at position $start")
        return when {
            name == "frac" -> {
                val numerator = parseRequiredGroup("fraction numerator")
                val denominator = parseRequiredGroup("fraction denominator")
                KernelExpression.Divide(numerator, denominator)
            }

            name == "sqrt" -> parseSqrt()

            name == "int" -> parseIntegral()

            name == "begin" -> parseEnvironment(start)

            name == "operatorname" -> parseOperatorName(start)

            name in KernelLatexParser.greekNames -> KernelExpression.Symbol(name)

            name in FUNCTION_COMMANDS -> parseFunctionCommand(FUNCTION_COMMANDS.getValue(name), start)

            name == "abs" -> parseFunctionCommand("abs", start)

            else -> unsupported("Unsupported LaTeX command \\$name", start)
        }
    }

    private fun parseSqrt(): KernelExpression {
        skipSpaces()
        var degree: KernelExpression? = null
        if (peek() == '[') {
            index++
            degree = parseRelation()
            skipSpaces()
            expect(']', "Missing closing bracket in root index")
        }
        val radicand = parseRequiredGroup("square-root radicand")
        return if (degree == null) {
            KernelExpression.FunctionCall("sqrt", listOf(radicand))
        } else {
            KernelExpression.FunctionCall("root", listOf(degree, radicand))
        }
    }

    private fun parseOperatorName(start: Int): KernelExpression {
        val name = parseRawTextGroup("function name")
        if (name.isBlank() || !name.all { it.isLetter() || it == '_' }) {
            unsupported("Unsupported operator name \\operatorname{$name}", start)
        }
        return parseFunctionCommand(name.lowercase(), start, allowUnknown = true)
    }

    private fun parseFunctionCommand(name: String, start: Int, allowUnknown: Boolean = false): KernelExpression {
        skipSpaces()
        if (peek() == '^' || peek() == '_') {
            unsupported("Function scripts are not supported", start)
        }
        val arguments = when (peek()) {
            '(' -> parseParenthesizedArguments()
            '{' -> listOf(parseGroup())
            else -> listOf(parsePower())
        }
        val expected = FUNCTION_ARGUMENT_COUNTS[name]
        if (expected != null) {
            if (arguments.size != expected) {
                invalid("Function $name expects $expected argument(s)", start)
            }
        } else if (!allowUnknown) {
            unsupported("Unsupported function $name", start)
        }
        return KernelExpression.FunctionCall(name, arguments)
    }

    private fun parseParenthesizedArguments(): List<KernelExpression> {
        expect('(', "Expected function arguments")
        val arguments = mutableListOf<KernelExpression>()
        skipSpaces()
        if (peek() == ')') invalid("Function requires at least one argument")
        while (true) {
            arguments += parseRelation()
            skipSpaces()
            when (peek()) {
                ',' -> index++

                ')' -> {
                    index++
                    return arguments
                }

                else -> invalid("Expected ',' or ')' in function arguments")
            }
        }
    }

    private fun parseEnvironment(start: Int): KernelExpression {
        skipSpaces()
        val environment = parseRawTextGroup("environment name")
        return when {
            environment == MatrixDelimiters.NONE.environment ||
                environment == MatrixDelimiters.PAREN.environment ||
                environment == MatrixDelimiters.BRACKET.environment -> parseMatrix(environment)

            environment == "cases" -> parseCases()

            else -> unsupported("Unsupported LaTeX environment $environment", start)
        }
    }

    private fun parseMatrix(environment: String): KernelExpression {
        val rows = mutableListOf<List<KernelExpression>>()
        var endedEarly = false
        while (!endedEarly) {
            skipSpaces()
            if (consumeEndEnvironment(environment)) break
            val row = mutableListOf<KernelExpression>()
            while (true) {
                skipSpaces()
                row += parseRelation()
                skipSpaces()
                when {
                    peek() == '&' -> index++

                    source.startsWith("\\\\", index) -> {
                        index += 2
                        break
                    }

                    consumeEndEnvironment(environment) -> {
                        endedEarly = true
                        break
                    }

                    else -> invalid("Expected '&', '\\\\', or \\end{$environment} in matrix")
                }
            }
            rows += row
        }
        if (rows.isEmpty()) invalid("Matrix must not be empty")
        if (rows.any { it.size != rows.first().size }) {
            invalid("Matrix rows must have the same number of columns")
        }
        return KernelExpression.Matrix(rows, delimitersFor(environment))
    }

    private fun parseCases(): KernelExpression {
        val branches = mutableListOf<PiecewiseBranch>()
        while (true) {
            skipSpaces()
            if (consumeEndEnvironment("cases")) break
            val value = parseRelation()
            skipSpaces()
            var condition: KernelExpression? = null
            if (peek() == '&') {
                index++
                skipSpaces()
                condition = parseRelation()
            }
            branches += PiecewiseBranch(value, condition)
            skipSpaces()
            when {
                source.startsWith("\\\\", index) -> index += 2
                consumeEndEnvironment("cases") -> break
                else -> invalid("Expected '\\\\' or \\end{cases} in piecewise expression")
            }
        }
        if (branches.isEmpty()) invalid("Piecewise expression must not be empty")
        return KernelExpression.Piecewise(branches)
    }

    private fun parseIntegral(): KernelExpression {
        var lower: KernelExpression? = null
        var upper: KernelExpression? = null
        while (true) {
            skipSpaces()
            when (peek()) {
                '_' -> {
                    index++
                    lower = parseLimit()
                }

                '^' -> {
                    index++
                    upper = parseLimit()
                }

                else -> break
            }
        }
        val previousStop = stopAtDifferential
        stopAtDifferential = true
        try {
            val integrand = parseAdditive()
            skipSpaces()
            if (!source.startsWith("\\,", index)) {
                invalid("Integral requires '\\,' before its differential")
            }
            index += 2
            skipSpaces()
            val variable = parseDifferentialVariable()
            return KernelExpression.Integral(integrand, variable, lower, upper)
        } finally {
            stopAtDifferential = previousStop
        }
    }

    private fun parseLimit(): KernelExpression {
        skipSpaces()
        return if (peek() == '{') parseGroup() else parsePrimary()
    }

    private fun parseDifferentialVariable(): String {
        skipSpaces()
        if (peek() == '\\') {
            val start = index
            val command = readCommandName()
            if (command == "mathrm") {
                val text = parseRawTextGroup("differential")
                if (text != "d") invalid("Unsupported differential \\mathrm{$text}", start)
                skipSpaces()
            } else if (command in KernelLatexParser.greekNames) {
                return command
            } else {
                invalid("Unsupported differential variable \\$command", start)
            }
        } else {
            if (peek() != 'd') invalid("Expected 'd' in integral differential")
            index++
            skipSpaces()
        }
        val ch = peek()
        if (ch.isLetter()) {
            index++
            return ch.toString()
        }
        if (ch == '\\') {
            val command = readCommandName()
            if (command in KernelLatexParser.greekNames) return command
            invalid("Unsupported integral variable \\$command")
        }
        invalid("Expected a variable after integral differential")
    }

    private fun parseRequiredGroup(label: String): KernelExpression {
        skipSpaces()
        if (peek() != '{') invalid("Expected '{' for $label")
        return parseGroup()
    }

    private fun parseGroup(): KernelExpression {
        expect('{', "Expected '{'")
        val value = parseRelation()
        skipSpaces()
        expect('}', "Missing closing brace")
        return value
    }

    private fun parseRawTextGroup(label: String): String {
        expect('{', "Expected '{' for $label")
        val start = index
        while (index < source.length && source[index] != '}') index++
        if (index >= source.length) invalid("Missing closing brace for $label")
        val text = source.substring(start, index).trim()
        index++
        return text
    }

    private fun parseNumber(): KernelExpression.Number {
        val start = index
        while (peek().isDigit()) index++
        if (peek() == '.') {
            index++
            val fractionStart = index
            while (peek().isDigit()) index++
            if (index == fractionStart) invalid("Invalid number at position $start")
        }
        if (peek() == 'e' || peek() == 'E') {
            val exponentStart = index
            index++
            if (peek() == '+' || peek() == '-') index++
            val digitsStart = index
            while (peek().isDigit()) index++
            if (index == digitsStart) index = exponentStart
        }
        val value = source.substring(start, index).toDoubleOrNull()
            ?: invalid("Invalid number at position $start")
        if (!value.isFinite()) invalid("Number must be finite at position $start")
        return KernelExpression.Number(value)
    }

    private fun consumeEndEnvironment(environment: String): Boolean {
        val saved = index
        if (!source.startsWith("\\end", index)) return false
        val command = readCommandName()
        if (command != "end") {
            index = saved
            return false
        }
        skipSpaces()
        val name = parseRawTextGroup("environment name")
        if (name != environment) {
            invalid("Mismatched environment: expected $environment, got $name", saved)
        }
        return true
    }

    private fun startsImplicitFactor(): Boolean {
        if (index >= source.length) return false
        val ch = source[index]
        return when {
            ch.isLetterOrDigit() || ch == '(' || ch == '{' -> true

            ch == '.' -> index + 1 < source.length && source[index + 1].isDigit()

            ch == '\\' -> {
                val command = commandAt(index) ?: return false
                command !in NON_FACTOR_COMMANDS
            }

            else -> false
        }
    }

    private fun relationAt(offset: Int): Pair<RelationOperator, Int>? {
        if (offset >= source.length) return null
        val ch = source[offset]
        val direct = when (ch) {
            '=' -> RelationOperator.EQUAL
            '<' -> RelationOperator.LESS
            '>' -> RelationOperator.GREATER
            else -> null
        }
        if (direct != null) return direct to (offset + 1)
        if (ch != '\\') return null
        val command = commandAt(offset) ?: return null
        val relation = when (command) {
            "le", "leq" -> RelationOperator.LESS_EQUAL
            "ge", "geq" -> RelationOperator.GREATER_EQUAL
            "ne", "neq" -> RelationOperator.NOT_EQUAL
            else -> return null
        }
        return relation to (offset + 1 + command.length)
    }

    private fun consumeCommand(vararg names: String): Boolean {
        skipSpaces()
        val command = commandAt(index) ?: return false
        if (command !in names) return false
        index += 1 + command.length
        return true
    }

    private fun readCommandName(): String {
        if (index >= source.length || source[index] != '\\') return ""
        index++
        val start = index
        while (index < source.length && source[index].isLetter()) index++
        return source.substring(start, index)
    }

    private fun commandAt(offset: Int): String? {
        if (offset >= source.length || source[offset] != '\\') return null
        var end = offset + 1
        while (end < source.length && source[end].isLetter()) end++
        if (end == offset + 1) return null
        return source.substring(offset + 1, end)
    }

    private fun skipSpaces() {
        while (index < source.length) {
            if (source[index].isWhitespace()) {
                index++
                continue
            }
            if (source.startsWith("\\,", index)) {
                if (stopAtDifferential) return
                index += 2
                continue
            }
            if (source.startsWith("\\;", index) || source.startsWith("\\!", index)) {
                index += 2
                continue
            }
            val command = commandAt(index)
            if (command == "quad" || command == "qquad") {
                index += 1 + command.length
                continue
            }
            break
        }
    }

    private fun expect(char: Char, message: String) {
        if (peek() != char) invalid(message)
        index++
    }

    private fun peek(): Char = if (index < source.length) source[index] else '\u0000'

    private fun delimitersFor(environment: String): MatrixDelimiters = when (environment) {
        MatrixDelimiters.PAREN.environment -> MatrixDelimiters.PAREN
        MatrixDelimiters.BRACKET.environment -> MatrixDelimiters.BRACKET
        else -> MatrixDelimiters.NONE
    }

    private fun unsupported(message: String, position: Int = index): Nothing =
        throw KernelSyntaxException(KernelErrorKind.UNSUPPORTED, position, message)

    private fun invalid(message: String, position: Int = index): Nothing =
        throw KernelSyntaxException(KernelErrorKind.INVALID_INPUT, position, message)

    private companion object {
        val FUNCTION_COMMANDS = mapOf(
            "sin" to "sin",
            "cos" to "cos",
            "tan" to "tan",
            "arcsin" to "asin",
            "arccos" to "acos",
            "arctan" to "atan",
            "sinh" to "sinh",
            "cosh" to "cosh",
            "tanh" to "tanh",
            "ln" to "ln",
            "log" to "log",
            "exp" to "exp",
            "min" to "min",
            "max" to "max"
        )
        val FUNCTION_ARGUMENT_COUNTS = mapOf(
            "sin" to 1,
            "cos" to 1,
            "tan" to 1,
            "asin" to 1,
            "acos" to 1,
            "atan" to 1,
            "sinh" to 1,
            "cosh" to 1,
            "tanh" to 1,
            "ln" to 1,
            "log" to 1,
            "exp" to 1,
            "sqrt" to 1,
            "root" to 2,
            "abs" to 1,
            "floor" to 1,
            "ceil" to 1,
            "round" to 1,
            "min" to 2,
            "max" to 2,
            "pow" to 2
        )
        val NON_FACTOR_COMMANDS = setOf(
            "end",
            "le",
            "leq",
            "ge",
            "geq",
            "ne",
            "neq",
            "cdot",
            "times",
            "quad",
            "qquad"
        )
    }
}
