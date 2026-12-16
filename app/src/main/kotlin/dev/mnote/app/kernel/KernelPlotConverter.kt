package dev.mnote.app.kernel

import dev.mnote.app.plot.PlotFactory
import dev.mnote.core.kernel.KernelPlot
import dev.mnote.core.kernel.KernelPlot2D
import dev.mnote.core.kernel.KernelPlot3D
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.Page
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSpec

data class KernelPlotRange(
    val xMin: Double,
    val xMax: Double,
    val yMin: Double? = null,
    val yMax: Double? = null,
    val samples: Int? = null
) {
    init {
        require(xMin.isFinite() && xMax.isFinite() && xMax > xMin) {
            "Plot x range must be finite and increasing"
        }
        require((yMin == null && yMax == null) || (yMin != null && yMax != null)) {
            "Plot y range needs both bounds"
        }
        require(yMin == null || (yMin.isFinite() && yMax != null && yMax.isFinite() && yMax > yMin)) {
            "Plot y range must be finite and increasing"
        }
        require(samples == null || samples > 0) { "Plot sample count must be positive" }
    }

    fun toParameters(): Map<String, String> = buildMap {
        put("xMin", xMin.toString())
        put("xMax", xMax.toString())
        yMin?.let { put("yMin", it.toString()) }
        yMax?.let { put("yMax", it.toString()) }
        samples?.let { put("samples", it.toString()) }
    }
}

object KernelPlotConverter {
    fun toSpec(plot: KernelPlot, sourceLatex: String): PlotSpec = when (plot) {
        is KernelPlot2D -> {
            require(plot.series.isNotEmpty()) { "Kernel returned no 2D plot series" }
            val series = plot.series.map { curve ->
                require(curve.points.isNotEmpty()) { "Kernel returned an empty plot series" }
                PlotCurve2D(
                    label = curve.label,
                    points = curve.points.map { PlotPoint2D(it.x, it.y) }
                )
            }
            PlotSpec.Curve2D(
                expressionLatex = sourceLatex,
                xMin = plot.xMin,
                xMax = plot.xMax,
                yMin = plot.yMin,
                yMax = plot.yMax,
                series = series
            )
        }

        is KernelPlot3D -> {
            val surface = plot.surfaces.firstOrNull()
                ?: throw IllegalArgumentException("Kernel returned no 3D surface")
            PlotSpec.Surface3D(
                expressionLatex = sourceLatex,
                xValues = surface.xValues,
                yValues = surface.yValues,
                zValues = surface.zValues
            )
        }
    }

    fun newPlotBlock(plot: KernelPlot, source: MathBlock, page: Page): NewPlotBlock {
        val is3D = plot is KernelPlot3D
        val width = page.spec.widthPt * if (is3D) SURFACE_WIDTH_FRACTION else CURVE_WIDTH_FRACTION
        val height = page.spec.heightPt * if (is3D) SURFACE_HEIGHT_FRACTION else CURVE_HEIGHT_FRACTION
        val maxX = (page.spec.widthPt - width).coerceAtLeast(0f)
        val maxY = (page.spec.heightPt - height).coerceAtLeast(0f)
        val x = (source.x + source.width / 2f - width / 2f).coerceIn(0f, maxX)
        val below = source.y + source.height + GAP_PT
        val y = if (below <= maxY) {
            below
        } else {
            ((page.spec.heightPt - height) / 2f).coerceIn(0f, maxY)
        }
        return NewPlotBlock(
            x = x,
            y = y,
            width = width,
            height = height,
            spec = toSpec(plot, source.latex),
            style = PlotFactory.defaultStyle(null),
            sourceMathId = source.id,
            sourceRevision = source.latex
        )
    }

    private const val CURVE_WIDTH_FRACTION = 0.58f
    private const val CURVE_HEIGHT_FRACTION = 0.4f
    private const val SURFACE_WIDTH_FRACTION = 0.52f
    private const val SURFACE_HEIGHT_FRACTION = 0.45f
    private const val GAP_PT = 12f
}
