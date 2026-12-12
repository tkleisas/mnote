package dev.mnote.app.plot

/**
 * Converts a deliberately small subset of authored LaTeX into the local plot
 * expression syntax. Unsupported commands fail instead of being silently
 * dropped.
 */
object LatexPlotNormalizer {
    private val fractions = Regex("""\\frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""")
    private val squareRoots = Regex("""\\sqrt\s*\{([^{}]*)\}""")
    private val powers = Regex("""\^\{([^{}]*)\}""")
    private val operatorNames = Regex("""\\operatorname\s*\{([^{}]*)\}""")

    private val functionNames = listOf(
        "sin", "cos", "tan", "asin", "acos", "atan", "sqrt", "abs",
        "exp", "ln", "log", "floor", "ceil", "round", "min", "max", "pow"
    )

    fun normalize(latex: String): String {
        var value = latex.trim()
        require(value.isNotEmpty()) { "Formula is empty" }
        value = value
            .replace("$", "")
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\displaystyle", "")
            .replace("\\,", "")
            .replace("\\!", "")
            .replace("\\;", "")
            .replace("\\ ", "")
            .replace("\\cdot", "*")
            .replace("\\times", "*")
            .replace("\\div", "/")
            .replace("\\pi", "pi")
            .replace("π", "pi")
            .replace("·", "*")
            .replace("×", "*")
            .replace("−", "-")
            .replace("−", "-")
            .replace("\\mathrm{e}", "e")
            .replace("\\text{e}", "e")

        value = operatorNames.replace(value) { match -> match.groupValues[1] }
        functionNames.forEach { name ->
            value = value.replace("\\$name", name)
        }

        while (true) {
            val next = fractions.replace(value) { match ->
                "((${match.groupValues[1]})/(${match.groupValues[2]}))"
            }
            if (next == value) break
            value = next
        }
        value = squareRoots.replace(value) { match -> "sqrt(${match.groupValues[1]})" }
        value = powers.replace(value) { match -> "^(${match.groupValues[1]})" }
        value = value.replace("{", "(").replace("}", ")")
        value = value.replace("[", "(").replace("]", ")")
        value = value.filterNot { it.isWhitespace() }
        require(!value.contains('\\')) {
            "Unsupported LaTeX command in plot expression"
        }
        return value
    }
}
