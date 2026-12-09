package dev.mnote.core.data

import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class MnoteArchiveCodecTest {
    private val now = Instant.parse("2026-12-09T18:00:00Z")

    @Suppress("LongMethod")
    private fun archive(): NotebookArchive {
        val notebook = Notebook(
            id = NotebookId("notebook-1"),
            title = "Geometry",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.DOTTED,
            createdAt = now,
            updatedAt = now
        )
        val ink = InkStroke(
            id = ItemId("ink-1"),
            z = 0,
            input = byteArrayOf(1, 2, 3),
            brush = BrushSpec(colorArgb = 0xFF1565C0.toInt(), sizePt = 2.5f),
            createdAt = now
        )
        val math = MathBlock(
            id = ItemId("math-1"),
            z = 1,
            x = 10f,
            y = 20f,
            width = 120f,
            height = 60f,
            latex = "x^2",
            svg = "<svg width=\"120\" height=\"60\"></svg>",
            svgWidth = 120f,
            svgHeight = 60f,
            createdAt = now
        )
        val shape = GeometryShape(
            id = ItemId("shape-1"),
            z = 2,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(10f, 10f), ShapePoint(90f, 60f)),
            style = GeometryStyle(
                strokeColorArgb = 0xFF1A1A1A.toInt(),
                strokeWidthPt = 2f,
                fillColorArgb = 0x221A1A1A
            ),
            createdAt = now,
            rotationDegrees = 30f
        )
        val image = ImageBlock(
            id = ItemId("image-1"),
            z = 3,
            x = 0f,
            y = 0f,
            width = 120f,
            height = 60f,
            png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            createdAt = now
        )
        val page = Page(
            id = PageId("page-1"),
            notebookId = notebook.id,
            position = 0,
            spec = notebook.pageSpec,
            background = PageTemplate.GRID,
            notes = "Speaker notes",
            inkStrokes = listOf(ink),
            mathBlocks = listOf(math),
            shapes = listOf(shape),
            images = listOf(image)
        )
        return NotebookArchive(notebook, listOf(page))
    }

    @Test
    fun `archive round-trips notebook pages and all item kinds`() {
        val encoded = MnoteArchiveCodec.encode(archive(), exportedAt = now)
        val decoded = MnoteArchiveCodec.decode(encoded)

        assertEquals("notebook-1", decoded.notebook.id.value)
        assertEquals("Geometry", decoded.notebook.title)
        assertEquals(PageSpec.A4_PORTRAIT, decoded.notebook.pageSpec)
        assertEquals(1, decoded.pages.size)
        val page = decoded.pages.single()
        assertEquals(PageTemplate.GRID, page.background)
        assertEquals("Speaker notes", page.notes)
        assertEquals("ink-1", page.inkStrokes.single().id.value)
        assertEquals(0xFF1565C0.toInt(), page.inkStrokes.single().brush.colorArgb)
        assertEquals("x^2", page.mathBlocks.single().latex)
        assertEquals(GeometryKind.RECTANGLE, page.shapes.single().kind)
        assertEquals(0x221A1A1A, page.shapes.single().style.fillColorArgb)
        assertEquals(90f, page.shapes.single().points.last().x)
        assertEquals(30f, page.shapes.single().rotationDegrees)
        assertEquals("image-1", page.images.single().id.value)
        assertEquals(120f, page.images.single().width)
    }

    @Test
    fun `archive with no notebook entry is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"mnote","version":1,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        val error = assertFailsWith<IllegalStateException> {
            MnoteArchiveCodec.decode(bytes)
        }
        assertTrue(error.message.orEmpty().contains("notebook.json"))
    }

    @Test
    fun `archive with an unsupported version is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"mnote","version":99,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `archive with an unsupported format is rejected`() {
        val bytes = zip(
            "manifest.json" to """
                {"format":"other","version":1,"exportedAt":"$now","notebookTitle":"x","pageCount":1}
            """.trimIndent()
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `non-zip input is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(byteArrayOf(1, 2, 3))
        }
    }

    @Test
    fun `unexpected archive entry is rejected`() {
        val bytes = zip(
            "manifest.json" to "{}",
            "extra.txt" to "not part of the format"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(bytes)
        }
    }

    @Test
    fun `archive entry expansion limit is enforced`() {
        val bytes = zip(
            "manifest.json" to "1234567890",
            "notebook.json" to "{}"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                bytes,
                MnoteArchiveCodec.ArchiveLimits(maxEntryBytes = 4)
            )
        }
    }

    @Test
    fun `archive total expansion limit is enforced`() {
        val bytes = zip(
            "manifest.json" to "1234",
            "notebook.json" to "5678"
        )

        assertFailsWith<IllegalArgumentException> {
            MnoteArchiveCodec.decode(
                bytes,
                MnoteArchiveCodec.ArchiveLimits(
                    maxEntryBytes = 100,
                    maxTotalUncompressedBytes = 7
                )
            )
        }
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
