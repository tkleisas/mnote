package dev.mnote.core.model

interface NotebookRepository {
    suspend fun createNotebook(title: String, spec: PageSpec, template: PageTemplate): NotebookWithFirstPage

    suspend fun listNotebooks(): List<NotebookSummary>

    suspend fun getNotebook(id: NotebookId): Notebook?

    suspend fun getPage(id: PageId): Page?

    suspend fun getFirstPage(notebookId: NotebookId): Page?

    suspend fun appendInkStroke(pageId: PageId, stroke: NewInkStroke): InkStroke

    suspend fun deleteNotebook(id: NotebookId)
}
