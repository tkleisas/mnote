package dev.mnote.core.model

import java.time.Instant

data class Notebook(
    val id: NotebookId,
    val title: String,
    val pageSpec: PageSpec,
    val defaultTemplate: PageTemplate,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class NotebookSummary(val id: NotebookId, val title: String, val updatedAt: Instant)

data class NotebookWithFirstPage(val notebook: Notebook, val firstPage: Page)
