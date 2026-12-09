package dev.mnote.app.render

import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class PageRenderOrderTest {
    private val now = Instant.parse("2026-12-10T08:00:00Z")

    @Test
    fun `render order interleaves every item kind by stored z`() {
        val page = Page(
            id = PageId("page-1"),
            notebookId = NotebookId("notebook-1"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(
                InkStroke(ItemId("ink-1"), z = 1, byteArrayOf(1), BrushSpec(), now)
            ),
            mathBlocks = listOf(
                MathBlock(
                    id = ItemId("math-1"),
                    z = 0,
                    x = 0f,
                    y = 0f,
                    width = 10f,
                    height = 10f,
                    latex = "x",
                    svg = "<svg/>",
                    svgWidth = 10f,
                    svgHeight = 10f,
                    createdAt = now
                )
            ),
            shapes = listOf(
                GeometryShape(
                    id = ItemId("shape-1"),
                    z = 2,
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f)),
                    style = GeometryStyle(
                        strokeColorArgb = 0xFF000000.toInt(),
                        strokeWidthPt = 1f
                    ),
                    createdAt = now
                )
            ),
            images = listOf(
                ImageBlock(
                    id = ItemId("image-1"),
                    z = 3,
                    x = 0f,
                    y = 0f,
                    width = 10f,
                    height = 10f,
                    png = byteArrayOf(1),
                    createdAt = now
                )
            )
        )

        val items = pageRenderItems(page)

        assertEquals(listOf(0, 1, 2, 3), items.map { it.z })
        assertTrue(items[0] is PageRenderItem.Math)
        assertTrue(items[1] is PageRenderItem.Ink)
        assertTrue(items[2] is PageRenderItem.Shape)
        assertTrue(items[3] is PageRenderItem.Image)
    }
}
