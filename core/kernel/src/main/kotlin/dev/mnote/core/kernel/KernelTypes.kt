package dev.mnote.core.kernel

enum class KernelOperation {
    SIMPLIFY,
    EXPAND,
    FACTOR,
    SOLVE,
    DIFFERENTIATE,
    INTEGRATE,
    EVALUATE,
    PLOT_2D,
    PLOT_3D
}

data class KernelCapabilities(
    val operations: Set<KernelOperation>,
    val supportsSteps: Boolean = false,
    val supportsPlots: Boolean = false,
    val maxInputChars: Int = 4096
) {
    init {
        require(maxInputChars > 0) { "Kernel input limit must be positive" }
    }

    fun supports(operation: KernelOperation): Boolean = operation in operations
}

data class KernelRequest(
    val id: String,
    val operation: KernelOperation,
    val latex: String,
    val variable: String = "x",
    val parameters: Map<String, String> = emptyMap()
) {
    init {
        require(id.isNotBlank()) { "Kernel request id must not be blank" }
        require(latex.isNotBlank()) { "Kernel request expression must not be blank" }
    }
}

data class KernelStep(val title: String, val latex: String)

data class KernelPoint2D(val x: Double, val y: Double) {
    init {
        require(x.isFinite() && y.isFinite()) { "Plot points must be finite" }
    }
}

data class KernelPoint3D(val x: Double, val y: Double, val z: Double) {
    init {
        require(x.isFinite() && y.isFinite() && z.isFinite()) {
            "Plot points must be finite"
        }
    }
}

data class KernelCurve2D(val label: String, val points: List<KernelPoint2D>)

data class KernelCurve3D(val label: String, val points: List<KernelPoint3D>)

/**
 * Sampled regular surface. zValues are indexed as zValues[yIndex][xIndex];
 * null marks an undefined sample. Rendering and export decide the camera,
 * lighting, and triangle budget.
 */
data class KernelSurface3D(
    val xValues: List<Double>,
    val yValues: List<Double>,
    val zValues: List<List<Double?>>,
    val xLabel: String = "x",
    val yLabel: String = "y",
    val zLabel: String = "z"
) {
    init {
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

sealed interface KernelPlot

data class KernelPlot2D(
    val series: List<KernelCurve2D>,
    val xMin: Double,
    val xMax: Double,
    val yMin: Double? = null,
    val yMax: Double? = null
) : KernelPlot {
    init {
        require(series.isNotEmpty()) { "A 2D plot needs at least one series" }
        require(xMin.isFinite() && xMax.isFinite() && xMax > xMin) {
            "Plot x bounds must be finite and increasing"
        }
        require(yMin == null || yMin.isFinite()) { "Plot y bounds must be finite" }
        require(yMax == null || yMax.isFinite()) { "Plot y bounds must be finite" }
    }
}

data class KernelPlot3D(
    val surfaces: List<KernelSurface3D> = emptyList(),
    val curves: List<KernelCurve3D> = emptyList()
) : KernelPlot {
    init {
        require(surfaces.isNotEmpty() || curves.isNotEmpty()) {
            "A 3D plot needs at least one surface or curve"
        }
    }
}

enum class KernelErrorKind {
    UNAVAILABLE,
    UNSUPPORTED,
    INVALID_INPUT,
    TIMEOUT,
    CANCELLED,
    INTERNAL
}

data class KernelError(val kind: KernelErrorKind, val message: String, val causeMessage: String? = null)

sealed interface KernelResult {
    val requestId: String

    data class Success(
        override val requestId: String,
        val latex: String? = null,
        val numeric: Double? = null,
        val steps: List<KernelStep> = emptyList(),
        val plot: KernelPlot? = null,
        val ast: String? = null
    ) : KernelResult

    data class Failure(override val requestId: String, val error: KernelError) : KernelResult
}
