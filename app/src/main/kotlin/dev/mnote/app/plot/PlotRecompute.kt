package dev.mnote.app.plot

import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotSpec

/**
 * Re-samples a linked plot from its current source formula while preserving the
 * plot's placement, style, camera, and identity. The caller commits the result
 * through the normal undoable plot-update path.
 */
object PlotRecompute {
    fun recompute(plot: PlotBlock, source: MathBlock): PlotBlock {
        require(plot.sourceMathId == source.id) {
            "Source formula does not match this plot"
        }
        val expression = LatexPlotNormalizer.normalize(source.latex)
        val updatedSpec = when (val spec = plot.spec) {
            is PlotSpec.Curve2D -> {
                val samples = spec.series.maxOfOrNull { it.points.size }
                    ?.minus(1)
                    ?.coerceAtLeast(MIN_RECOMPUTE_SAMPLES)
                    ?: DEFAULT_CURVE_SAMPLES
                PlotFactory.curve2D(
                    expressionText = expression,
                    xMin = spec.xMin,
                    xMax = spec.xMax,
                    samples = samples,
                    title = plot.style.title
                ).copy(
                    expressionLatex = source.latex,
                    yMin = spec.yMin,
                    yMax = spec.yMax
                )
            }

            is PlotSpec.Surface3D -> {
                val xMin = spec.xValues.first()
                val xMax = spec.xValues.last()
                val yMin = spec.yValues.first()
                val yMax = spec.yValues.last()
                val samples = (spec.xValues.size - 1).coerceAtLeast(MIN_RECOMPUTE_SAMPLES)
                PlotFactory.surface3D(
                    expressionText = expression,
                    xMin = xMin,
                    xMax = xMax,
                    yMin = yMin,
                    yMax = yMax,
                    samples = samples
                ).copy(
                    expressionLatex = source.latex,
                    camera = spec.camera,
                    surfaceStyle = spec.surfaceStyle
                )
            }
        }
        return plot.copy(
            spec = updatedSpec,
            sourceRevision = source.latex
        )
    }

    private const val MIN_RECOMPUTE_SAMPLES = 16
    private const val DEFAULT_CURVE_SAMPLES = 160
}
