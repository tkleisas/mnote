package dev.mnote.app.plot

import dev.mnote.core.model.PlotSpec
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

class PlotFactoryTest {
    @Test
    fun `samples a continuous 2d curve`() {
        val spec = PlotFactory.curve2D("x^2", 0.0, 2.0, samples = 20)

        assertEquals(1, spec.series.size)
        assertEquals(21, spec.series.single().points.size)
        assertEquals(4.0, spec.series.single().points.last().y, 0.0001)
    }

    @Test
    fun `splits discontinuities into segments`() {
        val spec = PlotFactory.curve2D("1/x", -1.0, 1.0, samples = 20)

        assertTrue(spec.series.size >= 2)
        assertTrue(spec.series.all { it.points.size >= 2 })
    }

    @Test
    fun `samples a 3d surface grid`() {
        val spec = PlotFactory.surface3D("x^2+y^2", -1.0, 1.0, -1.0, 1.0, samples = 12)

        assertEquals(13, spec.xValues.size)
        assertEquals(13, spec.yValues.size)
        assertEquals(13, spec.zValues.size)
        assertEquals(2.0, spec.zValues.first().first()!!, 0.0001)
    }

    @Test
    fun `rejects empty ranges and invalid expressions`() {
        assertFailsWith<IllegalArgumentException> {
            PlotFactory.curve2D("x", 1.0, 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            PlotFactory.curve2D("sqrt(-1)", 0.0, 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            PlotFactory.surface3D("sqrt(-1)", -1.0, 1.0, -1.0, 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            PlotFactory.curve2D("2*", 0.0, 1.0)
        }
    }

    @Test
    fun `sample counts are clamped to rendering budgets`() {
        val curve = PlotFactory.curve2D("x", 0.0, 1.0, samples = 100000)
        val surface = PlotFactory.surface3D("x+y", 0.0, 1.0, 0.0, 1.0, samples = 100000)

        assertTrue(curve.series.single().points.size <= 401)
        assertEquals(73, surface.xValues.size)
        assertEquals(73, surface.yValues.size)
        assertTrue((surface.xValues.size - 1) * (surface.yValues.size - 1) <= 5184)
    }

    @Test
    fun `default style carries the title`() {
        assertEquals("Parabola", PlotFactory.defaultStyle("Parabola").title)
        assertEquals(null, PlotFactory.defaultStyle(" ").title)
        assertTrue(PlotFactory.curve2D("x", 0.0, 1.0) is PlotSpec.Curve2D)
    }
}
