package dev.mnote.core.kernel

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.jupiter.api.Test

class KernelPlotTest {
    @Test
    fun `2d plots require finite increasing bounds`() {
        val plot = KernelPlot2D(
            series = listOf(
                KernelCurve2D("sin", listOf(KernelPoint2D(0.0, 0.0), KernelPoint2D(1.0, 0.8)))
            ),
            xMin = 0.0,
            xMax = 1.0
        )

        assertEquals(1, plot.series.size)
        assertFailsWith<IllegalArgumentException> { plot.copy(xMax = 0.0) }
        assertFailsWith<IllegalArgumentException> { plot.copy(series = emptyList()) }
    }

    @Test
    fun `3d surfaces validate their sample grid`() {
        val surface = KernelSurface3D(
            xValues = listOf(0.0, 1.0),
            yValues = listOf(0.0, 1.0),
            zValues = listOf(listOf(0.0, 0.0), listOf(0.0, 1.0))
        )

        assertEquals(2, surface.zValues.size)
        assertFailsWith<IllegalArgumentException> { surface.copy(zValues = listOf(listOf(0.0))) }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(zValues = listOf(listOf(0.0, Double.NaN), listOf(0.0, 1.0)))
        }
        assertFailsWith<IllegalArgumentException> {
            surface.copy(xValues = listOf(0.0))
        }
    }

    @Test
    fun `3d plots need a surface or curve`() {
        assertFailsWith<IllegalArgumentException> { KernelPlot3D() }
        assertFailsWith<IllegalArgumentException> {
            KernelPoint3D(Double.NaN, 0.0, 0.0)
        }
    }
}
