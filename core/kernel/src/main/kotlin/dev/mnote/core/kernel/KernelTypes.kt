package dev.mnote.core.kernel

enum class KernelOperation {
    SIMPLIFY,
    EXPAND,
    FACTOR,
    SOLVE,
    DIFFERENTIATE,
    INTEGRATE,
    EVALUATE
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

data class KernelPoint(val x: Double, val y: Double)

data class KernelPlotSeries(val label: String, val points: List<KernelPoint>)

data class KernelPlot(
    val series: List<KernelPlotSeries>,
    val xMin: Double,
    val xMax: Double,
    val yMin: Double? = null,
    val yMax: Double? = null
)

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
