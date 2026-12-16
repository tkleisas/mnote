package dev.mnote.core.model

/**
 * Batch payload updates for one page. Used by mixed-kind transforms and undo/
 * redo so every affected page object is committed in one transaction.
 */
data class PageObjectUpdates(
    val inkStrokes: List<InkStroke> = emptyList(),
    val sourceStrokes: List<InkStroke> = emptyList(),
    val mathBlocks: List<MathBlock> = emptyList(),
    val images: List<ImageBlock> = emptyList(),
    val shapes: List<GeometryShape> = emptyList(),
    val plots: List<PlotBlock> = emptyList()
) {
    val isEmpty: Boolean
        get() = inkStrokes.isEmpty() &&
            sourceStrokes.isEmpty() &&
            mathBlocks.isEmpty() &&
            images.isEmpty() &&
            shapes.isEmpty() &&
            plots.isEmpty()
}

data class PageObjectMetadata(val locked: Boolean = false, val hidden: Boolean = false, val opacity: Float = 1f) {
    init {
        require(opacity.isFinite() && opacity in 0f..1f) {
            "Object opacity must be between zero and one"
        }
    }
}
