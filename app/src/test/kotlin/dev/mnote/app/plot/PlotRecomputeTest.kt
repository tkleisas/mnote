package dev.mnote.app.plot

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCamera3D
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.PlotSurfaceStyle
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

class PlotRecomputeTest {
    private val math = MathBlock(
        id = ItemId("math-1"),
        z = 0,
        x = 0f,
        y = 0f,
        width = 40f,
        height = 20f,
        latex = "x^2",
        svg = "<svg width=\"40\" height=\"20\"></svg>",
        svgWidth = 40f,
        svgHeight = 20f,
        createdAt = Instant.EPOCH
    )

    @Test
    fun recomputesCurvePreservingPlacementStyleAndIdentity() {
        val plot = PlotBlock(
            id = ItemId("plot-1"),
            z = 2,
            x = 12f,
            y = 34f,
            width = 180f,
            height = 120f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "x",
                xMin = -1.0,
                xMax = 1.0,
                series = listOf(
                    PlotCurve2D(
                        label = "old",
                        points = listOf(PlotPoint2D(-1.0, 0.0), PlotPoint2D(1.0, 0.5)),
                        style = PlotSeriesStyle(colorArgb = 0xFFC62828.toInt())
                    )
                )
            ),
            style = PlotStyle(title = "Parabola"),
            createdAt = Instant.EPOCH,
            rotationDegrees = 15f,
            sourceMathId = math.id,
            sourceRevision = "x"
        )

        val updated = PlotRecompute.recompute(plot, math)
        val spec = assertIs<PlotSpec.Curve2D>(updated.spec)

        assertEquals("x^2", updated.sourceRevision)
        assertEquals(math.latex, spec.expressionLatex)
        assertEquals(plot.id, updated.id)
        assertEquals(plot.x, updated.x)
        assertEquals(plot.rotationDegrees, updated.rotationDegrees)
        assertEquals("Parabola", updated.style.title)
        assertEquals(-1.0, spec.series.first().points.first().x)
        assertEquals(1.0, spec.series.first().points.last().y, 0.0001)
    }

    @Test
    fun recomputesSurfacePreservingCameraAndSurfaceStyle() {
        val surfaceMath = math.copy(latex = "x^2+y^2")
        val camera = PlotCamera3D(yawDegrees = 50f, pitchDegrees = 20f, zoom = 1.4f)
        val surfaceStyle = PlotSurfaceStyle(
            colorArgb = 0xFF6A1B9A.toInt(),
            opacity = 0.6f,
            wireframe = true
        )
        val plot = PlotBlock(
            id = ItemId("plot-3d"),
            z = 0,
            x = 5f,
            y = 6f,
            width = 180f,
            height = 140f,
            spec = PlotSpec.Surface3D(
                expressionLatex = "x+y",
                xValues = listOf(-1.0, 0.0, 1.0),
                yValues = listOf(-1.0, 0.0, 1.0),
                zValues = listOf(
                    listOf(0.0, 0.0, 0.0),
                    listOf(0.0, 0.0, 0.0),
                    listOf(0.0, 0.0, 0.0)
                ),
                camera = camera,
                surfaceStyle = surfaceStyle
            ),
            style = PlotStyle(),
            createdAt = Instant.EPOCH,
            sourceMathId = surfaceMath.id,
            sourceRevision = "x+y"
        )

        val updated = PlotRecompute.recompute(plot, surfaceMath)
        val spec = assertIs<PlotSpec.Surface3D>(updated.spec)

        assertEquals(surfaceMath.latex, updated.sourceRevision)
        assertEquals(camera, spec.camera)
        assertEquals(surfaceStyle, spec.surfaceStyle)
        assertEquals(-1.0, spec.xValues.first())
        assertEquals(1.0, spec.xValues.last())
        assertTrue(spec.zValues.first().first() != null)
    }

    @Test
    fun rejectsMismatchedSourceAndInvalidLatex() {
        val plot = PlotBlock(
            id = ItemId("plot-1"),
            z = 0,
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
            sourceMathId = ItemId("other")
        )

        assertFailsWith<IllegalArgumentException> { PlotRecompute.recompute(plot, math) }
        assertFailsWith<IllegalArgumentException> {
            PlotRecompute.recompute(plot.copy(sourceMathId = math.id), math.copy(latex = "\\int x"))
        }
    }
}
