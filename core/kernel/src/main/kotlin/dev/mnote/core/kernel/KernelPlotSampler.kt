@file:Suppress("MagicNumber")

package dev.mnote.core.kernel

object KernelPlotSampler {
    const val DEFAULT_2D_SAMPLES = 160
    const val MIN_2D_SAMPLES = 16
    const val MAX_2D_SAMPLES = 400
    const val DEFAULT_3D_SAMPLES = 36
    const val MIN_3D_SAMPLES = 12
    const val MAX_3D_SAMPLES = 72

    fun sample2D(
        expression: KernelExpression,
        xMin: Double,
        xMax: Double,
        samples: Int = DEFAULT_2D_SAMPLES
    ): KernelPlot2D {
        requireRange(xMin, xMax, "x")
        val count = samples.coerceIn(MIN_2D_SAMPLES, MAX_2D_SAMPLES)
        val series = buildList {
            var segment = mutableListOf<KernelPoint2D>()
            fun flush() {
                if (segment.size >= 2) {
                    add(KernelCurve2D("y = ${KernelLatexRenderer.render(expression)}", segment.toList()))
                }
                segment = mutableListOf()
            }
            for (index in 0..count) {
                val x = xMin + (xMax - xMin) * index / count.toDouble()
                val y = expression.evaluate(mapOf("x" to x))
                if (y == null) {
                    flush()
                } else {
                    segment += KernelPoint2D(x, y)
                }
            }
            flush()
        }
        require(series.isNotEmpty()) { "Expression has no finite values in this range" }
        return KernelPlot2D(series = series, xMin = xMin, xMax = xMax)
    }

    fun sample3D(
        expression: KernelExpression,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double,
        samples: Int = DEFAULT_3D_SAMPLES
    ): KernelPlot3D {
        requireRange(xMin, xMax, "x")
        requireRange(yMin, yMax, "y")
        val count = samples.coerceIn(MIN_3D_SAMPLES, MAX_3D_SAMPLES)
        val xValues = (0..count).map { index ->
            xMin + (xMax - xMin) * index / count.toDouble()
        }
        val yValues = (0..count).map { index ->
            yMin + (yMax - yMin) * index / count.toDouble()
        }
        var finite = 0
        val zValues = yValues.map { y ->
            xValues.map { x ->
                expression.evaluate(mapOf("x" to x, "y" to y))?.also { finite++ }
            }
        }
        require(finite > 0) { "Expression has no finite values in this range" }
        return KernelPlot3D(
            surfaces = listOf(
                KernelSurface3D(
                    xValues = xValues,
                    yValues = yValues,
                    zValues = zValues
                )
            )
        )
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun sampleRequest(request: KernelRequest, expression: KernelExpression): KernelPlot = when (request.operation) {
        KernelOperation.PLOT_2D -> sample2D(
            expression = expression,
            xMin = request.doubleParameter("xMin") ?: -10.0,
            xMax = request.doubleParameter("xMax") ?: 10.0,
            samples = request.intParameter("samples") ?: DEFAULT_2D_SAMPLES
        )

        KernelOperation.PLOT_3D -> sample3D(
            expression = expression,
            xMin = request.doubleParameter("xMin") ?: -10.0,
            xMax = request.doubleParameter("xMax") ?: 10.0,
            yMin = request.doubleParameter("yMin") ?: -10.0,
            yMax = request.doubleParameter("yMax") ?: 10.0,
            samples = request.intParameter("samples") ?: DEFAULT_3D_SAMPLES
        )

        else -> throw KernelSyntaxException(
            KernelErrorKind.UNSUPPORTED,
            0,
            "${request.operation} is not a plotting operation"
        )
    }

    private fun KernelRequest.doubleParameter(name: String): Double? {
        val raw = parameters[name] ?: return null
        val value = raw.toDoubleOrNull()
        require(value != null && value.isFinite()) { "Kernel parameter $name must be finite" }
        return value
    }

    private fun KernelRequest.intParameter(name: String): Int? {
        val raw = parameters[name] ?: return null
        val value = raw.toIntOrNull()
        require(value != null) { "Kernel parameter $name must be an integer" }
        return value
    }

    private fun requireRange(minimum: Double, maximum: Double, axis: String) {
        require(minimum.isFinite() && maximum.isFinite() && maximum > minimum) {
            "Plot $axis range must be finite and increasing"
        }
    }
}
