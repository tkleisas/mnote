package dev.mnote.app.ui

import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import dev.mnote.core.model.NotebookWithFirstPage
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.time.Instant

class FakeNotebookRepository : NotebookRepository {
    private val notebooks = mutableListOf<Notebook>()
    private val pages = mutableMapOf<PageId, Page>()
    private val strokes = mutableMapOf<PageId, MutableList<InkStroke>>()
    private var nextId = 0

    var failNextLoad = false
    var failNextCreate = false
    var failNextAppend = false
    var lastCreated: NotebookWithFirstPage? = null

    override suspend fun createNotebook(title: String, spec: PageSpec, template: PageTemplate): NotebookWithFirstPage {
        if (failNextCreate) {
            failNextCreate = false
            error("create failed")
        }

        val now = Instant.parse("2026-12-08T10:00:00Z")
        val notebook = Notebook(
            id = NotebookId(id("notebook")),
            title = title.trim(),
            pageSpec = spec,
            defaultTemplate = template,
            createdAt = now,
            updatedAt = now
        )
        val page = Page(
            id = PageId(id("page")),
            notebookId = notebook.id,
            position = 0,
            spec = spec,
            background = template,
            notes = "",
            inkStrokes = emptyList()
        )
        notebooks += notebook
        pages[page.id] = page
        return NotebookWithFirstPage(notebook, page).also { lastCreated = it }
    }

    override suspend fun listNotebooks(): List<NotebookSummary> {
        if (failNextLoad) {
            failNextLoad = false
            error("load failed")
        }
        return notebooks.map {
            NotebookSummary(id = it.id, title = it.title, updatedAt = it.updatedAt)
        }
    }

    override suspend fun getNotebook(id: NotebookId): Notebook? = notebooks.firstOrNull { it.id == id }

    override suspend fun getPage(id: PageId): Page? = pages[id]?.withStrokes()

    override suspend fun getFirstPage(notebookId: NotebookId): Page? = pages.values
        .firstOrNull { it.notebookId == notebookId }
        ?.withStrokes()

    override suspend fun appendInkStrokes(pageId: PageId, strokes: List<NewInkStroke>): List<InkStroke> {
        if (failNextAppend) {
            failNextAppend = false
            error("append failed")
        }
        val pageStrokes = this.strokes.getOrPut(pageId) { mutableListOf() }
        return strokes.map { stroke ->
            InkStroke(
                id = ItemId(id("stroke")),
                z = pageStrokes.size,
                input = stroke.input,
                brush = stroke.brush,
                createdAt = Instant.parse("2026-12-08T10:01:00Z")
            ).also { pageStrokes += it }
        }
    }

    override suspend fun deleteNotebook(id: NotebookId) {
        notebooks.removeAll { it.id == id }
        pages.values
            .filter { it.notebookId == id }
            .forEach {
                pages.remove(it.id)
                strokes.remove(it.id)
            }
    }

    private fun Page.withStrokes(): Page = copy(inkStrokes = strokes[id].orEmpty())

    private fun id(prefix: String): String = "$prefix-${++nextId}"
}
