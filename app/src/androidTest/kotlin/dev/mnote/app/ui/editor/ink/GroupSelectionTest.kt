package dev.mnote.app.ui.editor.ink

import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class GroupSelectionTest {
    @Test
    fun buildsSelectionAndBoundsForAllGroupedObjectKinds() {
        val math = MathBlock(
            id = ItemId("math"),
            z = 0,
            x = 10f,
            y = 10f,
            width = 40f,
            height = 20f,
            latex = "x",
            svg = "<svg width=\"40\" height=\"20\"></svg>",
            svgWidth = 40f,
            svgHeight = 20f,
            createdAt = Instant.EPOCH
        )
        val image = ImageBlock(
            id = ItemId("image"),
            z = 1,
            x = 100f,
            y = 20f,
            width = 50f,
            height = 40f,
            png = byteArrayOf(1),
            createdAt = Instant.EPOCH
        )
        val plot = PlotBlock(
            id = ItemId("plot"),
            z = 2,
            x = 20f,
            y = 120f,
            width = 80f,
            height = 60f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "x",
                xMin = 0.0,
                xMax = 1.0,
                series = listOf(
                    PlotCurve2D("x", listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0)))
                )
            ),
            style = PlotStyle(),
            createdAt = Instant.EPOCH
        )
        val ungrouped = image.copy(id = ItemId("other"), x = 300f)
        val groupIds = mapOf(
            math.id to "g1",
            image.id to "g1",
            plot.id to "g1"
        )
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            images = listOf(image, ungrouped),
            plots = listOf(plot),
            groupIds = groupIds
        )

        val selection = buildGroupSelection(page, emptyList(), "g1")

        assertNotNull(selection)
        assertEquals(setOf(math.id), selection?.mathIds)
        assertEquals(setOf(image.id), selection?.imageIds)
        assertEquals(setOf(plot.id), selection?.plotIds)
        assertEquals(10f, selection?.bounds?.left)
        assertEquals(150f, selection?.bounds?.right)
        assertEquals(10f, selection?.bounds?.top)
        assertEquals(180f, selection?.bounds?.bottom)
    }
}
