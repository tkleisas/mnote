package dev.mnote.core.model

data class Page(
    val id: PageId,
    val notebookId: NotebookId,
    val position: Int,
    val spec: PageSpec,
    val background: PageTemplate,
    val notes: String,
    val inkStrokes: List<InkStroke>,
    val mathBlocks: List<MathBlock> = emptyList(),
    val shapes: List<GeometryShape> = emptyList(),
    val images: List<ImageBlock> = emptyList(),
    val plots: List<PlotBlock> = emptyList(),
    val hiddenInkStrokes: List<InkStroke> = emptyList(),
    val groupIds: Map<ItemId, String> = emptyMap(),
    val lockedIds: Set<ItemId> = emptySet(),
    val hiddenIds: Set<ItemId> = emptySet(),
    val opacities: Map<ItemId, Float> = emptyMap()
)

data class PageSummary(val id: PageId, val position: Int)
