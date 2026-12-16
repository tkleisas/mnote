@file:Suppress("LargeClass", "MagicNumber", "TooManyFunctions")

package dev.mnote.core.kernel

enum class KernelCorpusCategory {
    FRACTIONS,
    ROOTS,
    GREEK,
    POWERS,
    MATRICES,
    PIECEWISE,
    EQUATIONS,
    CALCULUS,
    NUMERIC,
    PLOT_2D,
    PLOT_3D,
    MALFORMED,
    UNSUPPORTED
}

enum class KernelCorpusExpectation {
    SUCCESS,
    INVALID_INPUT,
    UNSUPPORTED
}

data class KernelCorpusCase(
    val id: String,
    val category: KernelCorpusCategory,
    val operation: KernelOperation,
    val latex: String,
    val variable: String = "x",
    val parameters: Map<String, String> = emptyMap(),
    val expectation: KernelCorpusExpectation = KernelCorpusExpectation.SUCCESS,
    val expectedNumeric: Double? = null,
    val numericTolerance: Double = 1e-6
) {
    init {
        require(id.isNotBlank()) { "Corpus case id must not be blank" }
        require(latex.isNotBlank()) { "Corpus case expression must not be blank" }
    }

    fun toRequest(idPrefix: String = "corpus"): KernelRequest = KernelRequest(
        id = "$idPrefix-$id",
        operation = operation,
        latex = latex,
        variable = variable,
        parameters = parameters
    )
}

object KernelCorpus {
    val cases: List<KernelCorpusCase> = buildList {
        addAll(fractionCases())
        addAll(rootCases())
        addAll(greekCases())
        addAll(powerCases())
        addAll(matrixCases())
        addAll(piecewiseCases())
        addAll(calculusCases())
        addAll(numericCases())
        addAll(plot2DCases())
        addAll(plot3DCases())
        addAll(malformedCases())
        addAll(unsupportedCases())
    }

    val byId: Map<String, KernelCorpusCase> = cases.associateBy { it.id }

    fun byCategory(category: KernelCorpusCategory): List<KernelCorpusCase> = cases.filter { it.category == category }

    fun byOperation(operation: KernelOperation): List<KernelCorpusCase> = cases.filter { it.operation == operation }

    private fun fractionCases(): List<KernelCorpusCase> = listOf(
        success(
            "fraction-simplify-rational",
            KernelCorpusCategory.FRACTIONS,
            KernelOperation.SIMPLIFY,
            "\\frac{x^2-1}{x-1}"
        ),
        success(
            "fraction-evaluate-half",
            KernelCorpusCategory.FRACTIONS,
            KernelOperation.EVALUATE,
            "\\frac{1}{2}",
            expectedNumeric = 0.5
        ),
        success(
            "fraction-expand-product",
            KernelCorpusCategory.FRACTIONS,
            KernelOperation.EXPAND,
            "\\frac{1}{2}(x+2)"
        ),
        success(
            "fraction-solve-linear",
            KernelCorpusCategory.FRACTIONS,
            KernelOperation.SOLVE,
            "\\frac{x}{2}+\\frac{1}{3}=1"
        )
    )

    private fun rootCases(): List<KernelCorpusCase> = listOf(
        success(
            "root-simplify-square",
            KernelCorpusCategory.ROOTS,
            KernelOperation.SIMPLIFY,
            "\\sqrt{8}"
        ),
        success(
            "root-evaluate-square",
            KernelCorpusCategory.ROOTS,
            KernelOperation.EVALUATE,
            "\\sqrt{9}",
            expectedNumeric = 3.0
        ),
        success(
            "root-evaluate-cube",
            KernelCorpusCategory.ROOTS,
            KernelOperation.EVALUATE,
            "\\sqrt[3]{8}",
            expectedNumeric = 2.0
        ),
        success(
            "root-differentiate",
            KernelCorpusCategory.ROOTS,
            KernelOperation.DIFFERENTIATE,
            "\\sqrt{x}"
        )
    )

    private fun greekCases(): List<KernelCorpusCase> = listOf(
        success(
            "greek-simplify-alpha",
            KernelCorpusCategory.GREEK,
            KernelOperation.SIMPLIFY,
            "\\alpha + \\alpha"
        ),
        success(
            "greek-solve-linear",
            KernelCorpusCategory.GREEK,
            KernelOperation.SOLVE,
            "\\alpha x + \\beta = 0"
        ),
        success(
            "greek-evaluate-pi",
            KernelCorpusCategory.GREEK,
            KernelOperation.EVALUATE,
            "2\\pi",
            expectedNumeric = 2.0 * Math.PI
        )
    )

    private fun powerCases(): List<KernelCorpusCase> = listOf(
        success(
            "power-expand-binomial",
            KernelCorpusCategory.POWERS,
            KernelOperation.EXPAND,
            "(x+1)^2"
        ),
        success(
            "power-factor-difference",
            KernelCorpusCategory.POWERS,
            KernelOperation.FACTOR,
            "x^2-1"
        ),
        success(
            "power-differentiate-cubic",
            KernelCorpusCategory.POWERS,
            KernelOperation.DIFFERENTIATE,
            "x^3"
        ),
        success(
            "power-integrate-quadratic",
            KernelCorpusCategory.POWERS,
            KernelOperation.INTEGRATE,
            "x^2"
        ),
        success(
            "power-solve-quadratic",
            KernelCorpusCategory.EQUATIONS,
            KernelOperation.SOLVE,
            "x^2-4=0"
        ),
        success(
            "power-braces",
            KernelCorpusCategory.POWERS,
            KernelOperation.SIMPLIFY,
            "x^{2} + x^{2}"
        )
    )

    private fun matrixCases(): List<KernelCorpusCase> = listOf(
        success(
            "matrix-simplify-pmatrix",
            KernelCorpusCategory.MATRICES,
            KernelOperation.SIMPLIFY,
            "\\begin{pmatrix}1 & 2 \\\\ 3 & 4\\end{pmatrix}"
        ),
        success(
            "matrix-simplify-bmatrix",
            KernelCorpusCategory.MATRICES,
            KernelOperation.SIMPLIFY,
            "\\begin{bmatrix}x & 0 \\\\ 0 & y\\end{bmatrix}"
        )
    )

    private fun piecewiseCases(): List<KernelCorpusCase> = listOf(
        success(
            "piecewise-cases",
            KernelCorpusCategory.PIECEWISE,
            KernelOperation.SIMPLIFY,
            "\\begin{cases} x & x \\ge 0 \\\\ -x & x < 0 \\end{cases}"
        ),
        success(
            "piecewise-system",
            KernelCorpusCategory.PIECEWISE,
            KernelOperation.SOLVE,
            "\\begin{cases} x+y=1 \\\\ x-y=3 \\end{cases}"
        )
    )

    private fun calculusCases(): List<KernelCorpusCase> = listOf(
        success(
            "calculus-differentiate-sine",
            KernelCorpusCategory.CALCULUS,
            KernelOperation.DIFFERENTIATE,
            "\\sin(x)"
        ),
        success(
            "calculus-integrate-sine",
            KernelCorpusCategory.CALCULUS,
            KernelOperation.INTEGRATE,
            "\\sin(x)"
        ),
        success(
            "calculus-integral-notation",
            KernelCorpusCategory.CALCULUS,
            KernelOperation.SIMPLIFY,
            "\\int_{0}^{1} x^2 \\, dx"
        )
    )

    private fun numericCases(): List<KernelCorpusCase> = listOf(
        success(
            "numeric-decimal",
            KernelCorpusCategory.NUMERIC,
            KernelOperation.EVALUATE,
            "2.5",
            expectedNumeric = 2.5
        ),
        success(
            "numeric-negative-add",
            KernelCorpusCategory.NUMERIC,
            KernelOperation.EVALUATE,
            "-3 + 5",
            expectedNumeric = 2.0
        ),
        success(
            "numeric-pi-half",
            KernelCorpusCategory.NUMERIC,
            KernelOperation.EVALUATE,
            "\\frac{\\pi}{2}",
            expectedNumeric = Math.PI / 2.0
        )
    )

    private fun plot2DCases(): List<KernelCorpusCase> = listOf(
        plot2D("plot2d-parabola", "x^2", -2.0, 2.0, samples = 80),
        plot2D(
            "plot2d-sine",
            "\\sin(x)",
            -Math.PI,
            Math.PI,
            samples = 80
        ),
        plot2D("plot2d-rational", "\\frac{1}{x}", -1.0, 1.0, samples = 40),
        plot2D("plot2d-sqrt", "\\sqrt{x}", 0.0, 4.0, samples = 32),
        plot2D(
            "plot2d-trig-product",
            "\\sin(x)\\cos(x)",
            0.0,
            2.0 * Math.PI,
            samples = 64
        )
    )

    private fun plot3DCases(): List<KernelCorpusCase> = listOf(
        plot3D("plot3d-paraboloid", "x^2+y^2", -1.0, 1.0, -1.0, 1.0, samples = 24),
        plot3D("plot3d-saddle", "x^2-y^2", -1.0, 1.0, -1.0, 1.0, samples = 24),
        plot3D(
            "plot3d-ripple",
            "\\sin(x)\\cos(y)",
            -Math.PI,
            Math.PI,
            -Math.PI,
            Math.PI,
            samples = 24
        ),
        plot3D(
            "plot3d-dome",
            "\\sqrt{1-x^2-y^2}",
            -1.0,
            1.0,
            -1.0,
            1.0,
            samples = 24
        )
    )

    private fun malformedCases(): List<KernelCorpusCase> = listOf(
        failure("malformed-missing-operand", KernelOperation.SIMPLIFY, "x +", KernelCorpusExpectation.INVALID_INPUT),
        failure("malformed-fraction", KernelOperation.SIMPLIFY, "\\frac{x}{", KernelCorpusExpectation.INVALID_INPUT),
        failure("malformed-parenthesis", KernelOperation.SIMPLIFY, "(x+1", KernelCorpusExpectation.INVALID_INPUT),
        failure("malformed-power", KernelOperation.SIMPLIFY, "x^", KernelCorpusExpectation.INVALID_INPUT),
        failure("malformed-square-root", KernelOperation.SIMPLIFY, "\\sqrt{", KernelCorpusExpectation.INVALID_INPUT)
    )

    private fun unsupportedCases(): List<KernelCorpusCase> = listOf(
        failure(
            "unsupported-limit",
            KernelOperation.SIMPLIFY,
            "\\lim_{x \\to 0} \\frac{\\sin(x)}{x}",
            KernelCorpusExpectation.UNSUPPORTED
        ),
        failure(
            "unsupported-sum",
            KernelOperation.SIMPLIFY,
            "\\sum_{i=1}^{n} i",
            KernelCorpusExpectation.UNSUPPORTED
        ),
        failure(
            "unsupported-environment",
            KernelOperation.SIMPLIFY,
            "\\begin{align} x &= 1 \\end{align}",
            KernelCorpusExpectation.UNSUPPORTED
        ),
        failure(
            "unsupported-unknown-command",
            KernelOperation.SIMPLIFY,
            "\\foo{x}",
            KernelCorpusExpectation.UNSUPPORTED
        ),
        failure(
            "unsupported-subscript",
            KernelOperation.SIMPLIFY,
            "x_1 + y_1",
            KernelCorpusExpectation.UNSUPPORTED
        )
    )

    @Suppress("LongParameterList")
    private fun success(
        id: String,
        category: KernelCorpusCategory,
        operation: KernelOperation,
        latex: String,
        variable: String = "x",
        parameters: Map<String, String> = emptyMap(),
        expectedNumeric: Double? = null,
        numericTolerance: Double = 1e-6
    ): KernelCorpusCase = KernelCorpusCase(
        id = id,
        category = category,
        operation = operation,
        latex = latex,
        variable = variable,
        parameters = parameters,
        expectation = KernelCorpusExpectation.SUCCESS,
        expectedNumeric = expectedNumeric,
        numericTolerance = numericTolerance
    )

    private fun failure(
        id: String,
        operation: KernelOperation,
        latex: String,
        expectation: KernelCorpusExpectation
    ): KernelCorpusCase = KernelCorpusCase(
        id = id,
        category = if (expectation == KernelCorpusExpectation.UNSUPPORTED) {
            KernelCorpusCategory.UNSUPPORTED
        } else {
            KernelCorpusCategory.MALFORMED
        },
        operation = operation,
        latex = latex,
        expectation = expectation
    )

    private fun plot2D(id: String, latex: String, xMin: Double, xMax: Double, samples: Int): KernelCorpusCase = success(
        id = id,
        category = KernelCorpusCategory.PLOT_2D,
        operation = KernelOperation.PLOT_2D,
        latex = latex,
        parameters = mapOf(
            "xMin" to xMin.toString(),
            "xMax" to xMax.toString(),
            "samples" to samples.toString()
        )
    )

    @Suppress("LongParameterList")
    private fun plot3D(
        id: String,
        latex: String,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double,
        samples: Int
    ): KernelCorpusCase = success(
        id = id,
        category = KernelCorpusCategory.PLOT_3D,
        operation = KernelOperation.PLOT_3D,
        latex = latex,
        parameters = mapOf(
            "xMin" to xMin.toString(),
            "xMax" to xMax.toString(),
            "yMin" to yMin.toString(),
            "yMax" to yMax.toString(),
            "samples" to samples.toString()
        )
    )
}
