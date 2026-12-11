package dev.mnote.core.model

import java.time.Instant

/**
 * A first-class 2D or 3D plot object. The page transform places the plot on the
 * page; a 3D camera is stored separately in the plot specification.
 */
data class PlotBlock(
    val id: ItemId,
    val z: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val spec: PlotSpec,
    val style: PlotStyle,
    val createdAt: Instant,
    val rotationDegrees: Float = 0f,
    val sourceMathId: ItemId? = null,
    val sourceRevision: String? = null
) {
    init {
        require(z >= 0) { "Plot z-index must not be negative" }
        require(x.isFinite() && y.isFinite()) { "Plot position must be finite" }
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
            "Plot size must be positive"
        }
        require(rotationDegrees.isFinite()) { "Plot rotation must be finite" }
    }
}

data class NewPlotBlock(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val spec: PlotSpec,
    val style: PlotStyle = PlotStyle(),
    val sourceMathId: ItemId? = null,
    val sourceRevision: String? = null
) {
    init {
        require(x.isFinite() && y.isFinite()) { "Plot position must be finite" }
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
            "Plot size must be positive"
        }
    }
}

sealed interface PlotSpec {
    val expressionLatex: String

    data class Curve2D(
        override val expressionLatex: String,
        val xMin: Double,
        val xMax: Double,
        val yMin: Double? = null,
        val yMax: Double? = null,
        val series: List<PlotCurve2D>
    ) : PlotSpec {
        init {
            require(expressionLatex.isNotBlank()) { "Plot expression must not be blank" }
            require(xMin.isFinite() && xMax.isFinite() && xMax > xMin) {
                "Plot x bounds must be finite and increasing"
            }
            require(yMin == null || yMin.isFinite()) { "Plot y bounds must be finite" }
            require(yMax == null || yMax.isFinite()) { "Plot y bounds must be finite" }
            require(series.isNotEmpty()) { "A 2D plot needs at least one series" }
        }
    }

    data class Surface3D(
        override val expressionLatex: String,
        val xValues: List<Double>,
        val yValues: List<Double>,
        val zValues: List<List<Double?>>,
        val camera: PlotCamera3D = PlotCamera3D(),
        val surfaceStyle: PlotSurfaceStyle = PlotSurfaceStyle()
    ) : PlotSpec {
        init {
            require(expressionLatex.isNotBlank()) { "Plot expression must not be blank" }
            require(xValues.size >= 2 && yValues.size >= 2) {
                "A surface needs at least two samples per axis"
            }
            require(xValues.all { it.isFinite() } && yValues.all { it.isFinite() }) {
                "Surface coordinates must be finite"
            }
            require(zValues.size == yValues.size) {
                "Surface rows must match the y sample count"
            }
            require(zValues.all { it.size == xValues.size }) {
                "Surface columns must match the x sample count"
            }
            require(zValues.all { row -> row.all { it == null || it.isFinite() } }) {
                "Surface samples must be finite or null"
            }
        }
    }
}

data class PlotCurve2D(
    val label: String,
    val points: List<PlotPoint2D>,
    val style: PlotSeriesStyle = PlotSeriesStyle()
) {
    init {
        require(points.isNotEmpty()) { "A plot series needs at least one point" }
    }
}

data class PlotPoint2D(val x: Double, val y: Double) {
    init {
        require(x.isFinite() && y.isFinite()) { "Plot points must be finite" }
    }
}

data class PlotSeriesStyle(
    val colorArgb: Int = DEFAULT_PLOT_COLOR,
    val widthPt: Float = 1.5f,
    val dash: PlotDash = PlotDash.SOLID,
    val opacity: Float = 1f,
    val showMarkers: Boolean = false
) {
    init {
        require(widthPt.isFinite() && widthPt > 0f) { "Plot line width must be positive" }
        require(opacity.isFinite() && opacity in 0f..1f) {
            "Plot opacity must be between zero and one"
        }
    }
}

data class PlotSurfaceStyle(
    val colorArgb: Int = DEFAULT_SURFACE_COLOR,
    val opacity: Float = 0.85f,
    val wireframe: Boolean = false,
    val showAxes: Boolean = true
) {
    init {
        require(opacity.isFinite() && opacity in 0f..1f) {
            "Surface opacity must be between zero and one"
        }
    }
}

data class PlotStyle(
    val backgroundColorArgb: Int? = null,
    val axisColorArgb: Int = DEFAULT_AXIS_COLOR,
    val gridColorArgb: Int = DEFAULT_GRID_COLOR,
    val showAxes: Boolean = true,
    val showGrid: Boolean = true,
    val title: String? = null,
    val xLabel: String = "x",
    val yLabel: String = "y",
    val zLabel: String = "z"
)

data class PlotCamera3D(
    val yawDegrees: Float = 35f,
    val pitchDegrees: Float = 25f,
    val zoom: Float = 1f,
    val orthographic: Boolean = true
) {
    init {
        require(yawDegrees.isFinite() && pitchDegrees.isFinite()) {
            "Camera angles must be finite"
        }
        require(zoom.isFinite() && zoom > 0f) { "Camera zoom must be positive" }
    }
}

enum class PlotDash { SOLID, DASHED, DOTTED }

const val DEFAULT_PLOT_COLOR: Int = 0xFF1565C0.toInt()
const val DEFAULT_SURFACE_COLOR: Int = 0xFF2E7D32.toInt()
const val DEFAULT_AXIS_COLOR: Int = 0xFF424242.toInt()
const val DEFAULT_GRID_COLOR: Int = 0x33424242
