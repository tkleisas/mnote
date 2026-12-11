package dev.mnote.core.model

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PlotBlockTest {
    private val curve = PlotSpec.Curve2D(
        expressionLatex = "x^2",
        xMin = 0.0,
        xMax = 2.0,
        series = listOf(
            PlotCurve2D(
                label = "x^2",
                points = listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(2.0, 4.0))
            )
        )
    )

    @Test
    fun `valid plot block exposes its payload`() {
        val plot = PlotBlock(
            id = ItemId("plot-1"),
            z = 1,
            x = 10f,
            y = 20f,
            width = 180f,
            height = 100f,
            spec = curve,
            style = PlotStyle(title = "Parabola"),
            createdAt = Instant.EPOCH,
            rotationDegrees = 15f
        )

        assertEquals("Parabola", plot.style.title)
        assertEquals("x^2", plot.spec.expressionLatex)
        assertEquals(PlotDash.SOLID, PlotSeriesStyle().dash)
    }

    @Test
    fun `invalid plot placement is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            PlotBlock(
                id = ItemId("plot"),
                z = -1,
                x = 0f,
                y = 0f,
                width = 10f,
                height = 10f,
                spec = curve,
                style = PlotStyle(),
                createdAt = Instant.EPOCH
            )
        }
        assertFailsWith<IllegalArgumentException> {
            NewPlotBlock(0f, 0f, 0f, 10f, curve)
        }
        assertFailsWith<IllegalArgumentException> {
            NewPlotBlock(Float.NaN, 0f, 10f, 10f, curve)
        }
    }

    @Test
    fun `curve specs validate bounds and series`() {
        assertFailsWith<IllegalArgumentException> {
            curve.copy(xMax = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            curve.copy(yMin = Double.NaN)
        }
        assertFailsWith<IllegalArgumentException> {
            curve.copy(series = emptyList())
        }
        assertFailsWith<IllegalArgumentException> {
            curve.copy(expressionLatex = " ")
        }
        assertFailsWith<IllegalArgumentException> {
            PlotPoint2D(Double.NaN, 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            PlotCurve2D("empty", emptyList())
        }
    }

    @Test
    fun `surface specs validate grid dimensions`() {
        val surface = PlotSpec.Surface3D(
            expressionLatex = "x^2+y^2",
            xValues = listOf(-1.0, 0.0, 1.0),
            yValues = listOf(-1.0, 1.0),
            zValues = listOf(listOf(2.0, 1.0, 2.0), listOf(2.0, 1.0, 2.0))
        )

        assertEquals(3, surface.xValues.size)
        assertFailsWith<IllegalArgumentException> {
            surface.copy(xValues = listOf(0.0))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(yValues = listOf(0.0, Double.NaN))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(zValues = listOf(listOf(1.0, 2.0, 3.0)))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(zValues = listOf(listOf(1.0, 2.0), listOf(1.0, 2.0)))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(zValues = listOf(listOf(1.0, Double.NaN, 2.0), listOf(1.0, 2.0, 3.0)))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(expressionLatex = "")
        }
    }

    @Test
    fun `style and camera validation`() {
        assertFailsWith<IllegalArgumentException> { PlotSeriesStyle(widthPt = 0f) }
        assertFailsWith<IllegalArgumentException> { PlotSeriesStyle(opacity = 2f) }
        assertFailsWith<IllegalArgumentException> { PlotSurfaceStyle(opacity = -1f) }
        assertFailsWith<IllegalArgumentException> { PlotCamera3D(yawDegrees = Float.NaN) }
        assertFailsWith<IllegalArgumentException> { PlotCamera3D(zoom = 0f) }
    }
}
