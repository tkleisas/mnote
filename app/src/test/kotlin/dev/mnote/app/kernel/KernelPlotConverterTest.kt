package dev.mnote.app.kernel

import dev.mnote.core.kernel.KernelCurve2D
import dev.mnote.core.kernel.KernelCurve3D
import dev.mnote.core.kernel.KernelPlot2D
import dev.mnote.core.kernel.KernelPlot3D
import dev.mnote.core.kernel.KernelPoint2D
import dev.mnote.core.kernel.KernelPoint3D
import dev.mnote.core.kernel.KernelSurface3D
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotSpec
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class KernelPlotConverterTest {
    private val source = MathBlock(
        id = ItemId("source-math"),
        z = 0,
        x = 80f,
        y = 50f,
        width = 40f,
        height = 20f,
        latex = "x^2",
        svg = "<svg/>",
        svgWidth = 40f,
        svgHeight = 20f,
        createdAt = Instant.EPOCH
    )
    private val page = Page(
        id = PageId("page"),
        notebookId = NotebookId("notebook"),
        position = 0,
        spec = PageSpec(200f, 300f),
        background = PageTemplate.BLANK,
        notes = "",
        inkStrokes = emptyList()
    )

    @Test
    fun convertsKernelCurveToLinkedPlotSpecAndPlacement() {
        val plot = KernelPlot2D(
            series = listOf(
                KernelCurve2D(
                    label = "y = x",
                    points = listOf(KernelPoint2D(0.0, 0.0), KernelPoint2D(1.0, 1.0))
                )
            ),
            xMin = 0.0,
            xMax = 1.0,
            yMin = 0.0,
            yMax = 2.0
        )

        val spec = assertIs<PlotSpec.Curve2D>(
            KernelPlotConverter.toSpec(plot, source.latex)
        )
        assertEquals("x^2", spec.expressionLatex)
        assertEquals(0.0, spec.xMin)
        assertEquals(1.0, spec.xMax)
        assertEquals(0.0, spec.yMin)
        assertEquals(2.0, spec.yMax)
        assertEquals("y = x", spec.series.single().label)
        assertEquals(1.0, spec.series.single().points.last().y)

        val block = KernelPlotConverter.newPlotBlock(plot, source, page)
        assertEquals(source.id, block.sourceMathId)
        assertEquals(source.latex, block.sourceRevision)
        assertEquals(200f * 0.58f, block.width, 0.01f)
        assertEquals(300f * 0.4f, block.height, 0.01f)
        assertEquals(42f, block.x, 0.01f)
        assertEquals(82f, block.y, 0.01f)
        assertTrue(block.spec is PlotSpec.Curve2D)
    }

    @Test
    fun convertsKernelSurfaceAndFallsBackToCenteredPlacement() {
        val surface = KernelSurface3D(
            xValues = listOf(0.0, 1.0),
            yValues = listOf(0.0, 1.0),
            zValues = listOf(listOf(0.0, 0.0), listOf(0.0, 1.0))
        )
        val plot = KernelPlot3D(surfaces = listOf(surface))

        val spec = assertIs<PlotSpec.Surface3D>(
            KernelPlotConverter.toSpec(plot, "x+y")
        )
        assertEquals("x+y", spec.expressionLatex)
        assertEquals(1.0, spec.zValues.last().last())

        val nearBottom = source.copy(y = 250f)
        val block = KernelPlotConverter.newPlotBlock(plot, nearBottom, page)
        assertEquals(200f * 0.52f, block.width, 0.01f)
        assertEquals(300f * 0.45f, block.height, 0.01f)
        assertEquals((300f - 300f * 0.45f) / 2f, block.y, 0.01f)
        assertEquals(source.id, block.sourceMathId)
    }

    @Test
    fun rejectsUnsupportedOrEmptyKernelPlots() {
        assertFailsWith<IllegalArgumentException> {
            KernelPlotConverter.toSpec(
                KernelPlot3D(
                    curves = listOf(
                        KernelCurve3D("curve", listOf(KernelPoint3D(0.0, 0.0, 0.0)))
                    )
                ),
                "x"
            )
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotConverter.toSpec(
                KernelPlot2D(
                    series = listOf(KernelCurve2D("empty", emptyList())),
                    xMin = 0.0,
                    xMax = 1.0
                ),
                "x"
            )
        }
    }

    @Test
    fun validatesAndSerializesPlotRangeParameters() {
        val curve = KernelPlotRange(-2.0, 2.0, samples = 40)
        assertEquals(
            mapOf("xMin" to "-2.0", "xMax" to "2.0", "samples" to "40"),
            curve.toParameters()
        )
        val surface = KernelPlotRange(-1.0, 1.0, -2.0, 2.0)
        assertEquals(
            mapOf(
                "xMin" to "-1.0",
                "xMax" to "1.0",
                "yMin" to "-2.0",
                "yMax" to "2.0"
            ),
            surface.toParameters()
        )
        assertNull(surface.samples)
        assertFailsWith<IllegalArgumentException> { KernelPlotRange(2.0, 2.0) }
        assertFailsWith<IllegalArgumentException> { KernelPlotRange(0.0, 1.0, yMin = 0.0) }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotRange(0.0, 1.0, yMin = 1.0, yMax = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotRange(0.0, 1.0, samples = 0)
        }
    }
}
