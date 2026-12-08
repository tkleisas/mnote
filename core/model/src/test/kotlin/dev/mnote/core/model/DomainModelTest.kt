package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class DomainModelTest {
    private val now: Instant = Instant.parse("2026-12-08T10:15:30Z")

    @Test
    fun `ids are value types with readable values`() {
        val notebookId = NotebookId("notebook")
        val pageId = PageId("page")
        val itemId = ItemId("item")

        assertEquals("notebook", notebookId.value)
        assertEquals("page", pageId.value)
        assertEquals("item", itemId.value)
        assertEquals(NotebookId("notebook"), notebookId)
        assertEquals(PageId("page"), pageId)
        assertEquals(ItemId("item"), itemId)
    }

    @Test
    fun `notebook and page entities retain their data`() {
        val notebook = Notebook(
            id = NotebookId("notebook"),
            title = "Calculus",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.DOTTED,
            createdAt = now,
            updatedAt = now
        )
        val summary = NotebookSummary(
            id = notebook.id,
            title = notebook.title,
            updatedAt = now
        )
        val stroke = InkStroke(
            id = ItemId("stroke"),
            z = 0,
            input = byteArrayOf(1, 2, 3),
            brush = BrushSpec(),
            createdAt = now
        )
        val page = Page(
            id = PageId("page"),
            notebookId = notebook.id,
            position = 0,
            spec = notebook.pageSpec,
            background = PageTemplate.DOTTED,
            notes = "",
            inkStrokes = listOf(stroke)
        )
        val withPage = NotebookWithFirstPage(notebook, page)

        assertEquals("Calculus", withPage.notebook.title)
        assertEquals("Calculus", summary.title)
        assertEquals(notebook.id, withPage.firstPage.notebookId)
        assertEquals(1, page.inkStrokes.size)
        assertEquals(notebook, notebook.copy())
        assertEquals(page, page.copy())
        assertEquals(summary, summary.copy())
        assertEquals(withPage, withPage.copy())
        assertEquals(stroke, stroke.copy())
        assertContentEquals(byteArrayOf(1, 2, 3), stroke.input)
        assertEquals(5, PageTemplate.entries.size)
    }

    @Test
    fun `ink stroke validates its z-index and input`() {
        shouldThrow<IllegalArgumentException> {
            InkStroke(
                id = ItemId("stroke"),
                z = -1,
                input = byteArrayOf(1),
                brush = BrushSpec(),
                createdAt = now
            )
        }
        shouldThrow<IllegalArgumentException> {
            InkStroke(
                id = ItemId("stroke"),
                z = 0,
                input = byteArrayOf(),
                brush = BrushSpec(),
                createdAt = now
            )
        }
    }

    @Test
    fun `new strokes are valid and brush constraints are enforced`() {
        val stroke = NewInkStroke(
            input = byteArrayOf(1),
            brush = BrushSpec(colorArgb = 0xFF0000FF.toInt())
        )
        assertContentEquals(byteArrayOf(1), stroke.input)

        shouldThrow<IllegalArgumentException> {
            BrushSpec(sizePt = 0f, epsilon = 0.1f)
        }
        shouldThrow<IllegalArgumentException> {
            BrushSpec(sizePt = 2f, epsilon = 0f)
        }
    }

    @Test
    fun `uuid generator produces unique non-blank ids`() {
        val generator = UuidIdGenerator()

        val first = generator.newId()
        val second = generator.newId()

        assertTrue(first.isNotBlank())
        assertTrue(second.isNotBlank())
        assertNotEquals(first, second)
    }

    @Test
    fun `viewport rejects a non-positive scale`() {
        shouldThrow<IllegalArgumentException> {
            PageViewport(scale = 0f, offsetX = 0f, offsetY = 0f)
        }
    }
}
