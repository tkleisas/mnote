package dev.mnote.core.model

data class Page(
    val id: PageId,
    val notebookId: NotebookId,
    val position: Int,
    val spec: PageSpec,
    val background: PageTemplate,
    val notes: String,
    val inkStrokes: List<InkStroke>
)

data class PageSummary(val id: PageId, val position: Int)
