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
    val hiddenInkStrokes: List<InkStroke> = emptyList()
)

data class PageSummary(val id: PageId, val position: Int)
