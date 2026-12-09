package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class NotebookArchiveTest {
    private val now: Instant = Instant.parse("2026-12-09T19:00:00Z")

    private fun notebook(id: String = "notebook") = Notebook(
        id = NotebookId(id),
        title = "Archive",
        pageSpec = PageSpec.A4_PORTRAIT,
        defaultTemplate = PageTemplate.DOTTED,
        createdAt = now,
        updatedAt = now
    )

    private fun page(notebookId: NotebookId, id: String = "page") = Page(
        id = PageId(id),
        notebookId = notebookId,
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.DOTTED,
        notes = "",
        inkStrokes = emptyList()
    )

    @Test
    fun `archive requires at least one page`() {
        val notebook = notebook()

        shouldThrow<IllegalArgumentException> {
            NotebookArchive(notebook, emptyList())
        }
    }

    @Test
    fun `archive pages must belong to the notebook`() {
        val notebook = notebook()

        shouldThrow<IllegalArgumentException> {
            NotebookArchive(
                notebook,
                listOf(page(NotebookId("other")))
            )
        }
    }

    @Test
    fun `valid archive retains its notebook and pages`() {
        val notebook = notebook()
        val page = page(notebook.id)

        val archive = NotebookArchive(notebook, listOf(page))

        assertEquals(notebook, archive.notebook)
        assertEquals(listOf(page), archive.pages)
    }
}
