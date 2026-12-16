package dev.mnote.app.plot

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class PlotSourceTest {
    private val math = MathBlock(
        id = ItemId("math-1"),
        z = 0,
        x = 0f,
        y = 0f,
        width = 40f,
        height = 20f,
        latex = "x",
        svg = "<svg width=\"40\" height=\"20\"></svg>",
        svgWidth = 40f,
        svgHeight = 20f,
        createdAt = Instant.EPOCH
    )
    private val plot = PlotBlock(
        id = ItemId("plot-1"),
        z = 1,
        x = 0f,
        y = 0f,
        width = 100f,
        height = 80f,
        spec = PlotSpec.Curve2D(
            expressionLatex = "x",
            xMin = 0.0,
            xMax = 1.0,
            series = listOf(
                PlotCurve2D("x", listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0)))
            )
        ),
        style = PlotStyle(),
        createdAt = Instant.EPOCH,
        sourceMathId = math.id,
        sourceRevision = math.latex
    )

    @Test
    fun `plot is current while source latex matches`() {
        val page = page(plot, listOf(math))

        assertFalse(plot.isStale(page))
    }

    @Test
    fun `plot becomes stale when source changes or disappears`() {
        val changed = page(plot, listOf(math.copy(latex = "x^2")))
        val missing = page(plot, emptyList())

        assertTrue(plot.isStale(changed))
        assertTrue(plot.isStale(missing))
        assertFalse(plot.copy(sourceMathId = null).isStale(changed))
        val nullRevision = plot.copy(sourceRevision = null)
        assertTrue(
            nullRevision.isStale(page(nullRevision, listOf(math))),
            "sourceRevision=${nullRevision.sourceRevision} latex=${math.latex}"
        )
    }

    @Test
    fun accessibilityLabelPrefersTitleThenExpression() {
        assertEquals("x", plot.accessibilityLabel())
        assertEquals(
            "Chart title",
            plot.copy(style = plot.style.copy(title = "Chart title")).accessibilityLabel()
        )
    }

    private fun page(plot: PlotBlock, mathBlocks: List<MathBlock>): Page = Page(
        id = PageId("page"),
        notebookId = dev.mnote.core.model.NotebookId("notebook"),
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.BLANK,
        notes = "",
        inkStrokes = emptyList(),
        mathBlocks = mathBlocks,
        plots = listOf(plot)
    )
}
