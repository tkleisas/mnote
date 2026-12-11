package dev.mnote.app.plot

import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle

object PlotFactory {
    private const val DEFAULT_2D_SAMPLES = 160
    private const val MIN_2D_SAMPLES = 16
    private const val MAX_2D_SAMPLES = 400
    private const val DEFAULT_3D_SAMPLES = 36
    private const val MIN_3D_SAMPLES = 12
    private const val MAX_3D_SAMPLES = 72

    fun curve2D(
        expressionText: String,
        xMin: Double,
        xMax: Double,
        samples: Int = DEFAULT_2D_SAMPLES,
        title: String? = null
    ): PlotSpec.Curve2D {
        require(xMin.isFinite() && xMax.isFinite() && xMax > xMin) {
            "x range must be finite and increasing"
        }
        val count = samples.coerceIn(MIN_2D_SAMPLES, MAX_2D_SAMPLES)
        val expression = PlotExpression.parse(expressionText)
        val points = (0..count).map { index ->
            val x = xMin + (xMax - xMin) * index / count.toDouble()
            x to expression.evaluate(x)
        }
        val series = buildList {
            var segment = mutableListOf<PlotPoint2D>()
            fun flush() {
                if (segment.size >= 2) {
                    add(PlotCurve2D(title ?: expressionText, segment.toList()))
                }
                segment = mutableListOf()
            }
            points.forEach { (x, y) ->
                if (y == null) {
                    flush()
                } else {
                    segment += PlotPoint2D(x, y)
                }
            }
            flush()
        }
        require(series.isNotEmpty()) { "Expression has no finite values in this range" }
        return PlotSpec.Curve2D(
            expressionLatex = expressionText,
            xMin = xMin,
            xMax = xMax,
            series = series
        )
    }

    fun surface3D(
        expressionText: String,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double,
        samples: Int = DEFAULT_3D_SAMPLES
    ): PlotSpec.Surface3D {
        require(xMin.isFinite() && xMax.isFinite() && xMax > xMin) {
            "x range must be finite and increasing"
        }
        require(yMin.isFinite() && yMax.isFinite() && yMax > yMin) {
            "y range must be finite and increasing"
        }
        val count = samples.coerceIn(MIN_3D_SAMPLES, MAX_3D_SAMPLES)
        val expression = PlotExpression.parse(expressionText)
        val xValues = (0..count).map { index ->
            xMin + (xMax - xMin) * index / count.toDouble()
        }
        val yValues = (0..count).map { index ->
            yMin + (yMax - yMin) * index / count.toDouble()
        }
        var finite = 0
        val zValues = yValues.map { y ->
            xValues.map { x ->
                expression.evaluate(x, y)?.also { finite++ }
            }
        }
        require(finite > 0) { "Expression has no finite values in this range" }
        return PlotSpec.Surface3D(
            expressionLatex = expressionText,
            xValues = xValues,
            yValues = yValues,
            zValues = zValues
        )
    }

    fun defaultStyle(title: String?): PlotStyle = PlotStyle(title = title?.takeIf { it.isNotBlank() })
}
