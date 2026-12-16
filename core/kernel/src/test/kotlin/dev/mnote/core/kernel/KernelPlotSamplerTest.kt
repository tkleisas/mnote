package dev.mnote.core.kernel

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class KernelPlotSamplerTest {
    @Test
    fun `samples a 2d curve and splits discontinuities`() {
        val parabola = KernelPlotSampler.sample2D(
            KernelLatexParser.parse("x^2"),
            xMin = -2.0,
            xMax = 2.0,
            samples = 20
        )
        assertEquals(21, parabola.series.single().points.size)
        assertEquals(0.0, parabola.series.single().points[10].y, 1e-9)
        assertEquals(4.0, parabola.series.single().points.last().y, 1e-9)
        assertEquals("y = x^{2}", parabola.series.single().label)

        val rational = KernelPlotSampler.sample2D(
            KernelLatexParser.parse("\\frac{1}{x}"),
            xMin = -1.0,
            xMax = 1.0,
            samples = 20
        )
        assertTrue(rational.series.size >= 2)
        assertTrue(rational.series.all { it.points.size >= 2 })
    }

    @Test
    fun `samples a 3d surface grid with undefined holes`() {
        val paraboloid = KernelPlotSampler.sample3D(
            KernelLatexParser.parse("x^2+y^2"),
            xMin = -1.0,
            xMax = 1.0,
            yMin = -1.0,
            yMax = 1.0,
            samples = 12
        )
        val surface = paraboloid.surfaces.single()
        assertEquals(13, surface.xValues.size)
        assertEquals(13, surface.yValues.size)
        assertEquals(2.0, surface.zValues.first().first()!!, 1e-9)
        assertEquals(0.0, surface.zValues[6][6]!!, 1e-9)

        val dome = KernelPlotSampler.sample3D(
            KernelLatexParser.parse("\\sqrt{1-x^2-y^2}"),
            xMin = -1.0,
            xMax = 1.0,
            yMin = -1.0,
            yMax = 1.0,
            samples = 12
        ).surfaces.single()
        assertNull(dome.zValues.first().first())
        assertEquals(1.0, dome.zValues[6][6]!!, 1e-9)
    }

    @Test
    fun `plot sample counts are clamped and invalid ranges are rejected`() {
        val curve = KernelPlotSampler.sample2D(
            KernelLatexParser.parse("x"),
            0.0,
            1.0,
            samples = 100_000
        )
        val surface = KernelPlotSampler.sample3D(
            KernelLatexParser.parse("x+y"),
            0.0,
            1.0,
            0.0,
            1.0,
            samples = 100_000
        ).surfaces.single()
        assertEquals(401, curve.series.single().points.size)
        assertEquals(73, surface.xValues.size)
        assertEquals(73, surface.yValues.size)

        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sample2D(KernelLatexParser.parse("x"), 1.0, 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sample3D(KernelLatexParser.parse("x"), 0.0, 1.0, 1.0, 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sample2D(KernelLatexParser.parse("\\sqrt{-1}"), 0.0, 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sample3D(
                KernelLatexParser.parse("\\sqrt{-1}"),
                0.0,
                1.0,
                0.0,
                1.0
            )
        }
    }

    @Test
    fun `sample request reads parameters and defaults`() {
        val defaults = KernelRequest(
            "plot-default",
            KernelOperation.PLOT_2D,
            "x"
        )
        val defaultPlot = assertIs<KernelPlot2D>(
            KernelPlotSampler.sampleRequest(defaults, KernelLatexParser.parse("x"))
        )
        assertEquals(-10.0, defaultPlot.xMin)
        assertEquals(10.0, defaultPlot.xMax)
        assertEquals(161, defaultPlot.series.single().points.size)

        val custom = KernelRequest(
            "plot-custom",
            KernelOperation.PLOT_3D,
            "x+y",
            parameters = mapOf(
                "xMin" to "-1",
                "xMax" to "1",
                "yMin" to "-2",
                "yMax" to "2",
                "samples" to "12"
            )
        )
        val customPlot = assertIs<KernelPlot3D>(
            KernelPlotSampler.sampleRequest(custom, KernelLatexParser.parse("x+y"))
        )
        assertEquals(13, customPlot.surfaces.single().xValues.size)
        assertNotNull(customPlot.surfaces.single().zValues.first().first())

        val defaults3D = KernelRequest(
            "plot-3d-default",
            KernelOperation.PLOT_3D,
            "x+y"
        )
        val default3D = assertIs<KernelPlot3D>(
            KernelPlotSampler.sampleRequest(defaults3D, KernelLatexParser.parse("x+y"))
        )
        assertEquals(37, default3D.surfaces.single().xValues.size)

        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sampleRequest(
                defaults.copy(parameters = mapOf("xMin" to "not-a-number")),
                KernelLatexParser.parse("x")
            )
        }
        assertFailsWith<IllegalArgumentException> {
            KernelPlotSampler.sampleRequest(
                defaults.copy(parameters = mapOf("samples" to "many")),
                KernelLatexParser.parse("x")
            )
        }
        val unsupported = assertFailsWith<KernelSyntaxException> {
            KernelPlotSampler.sampleRequest(
                defaults.copy(operation = KernelOperation.SIMPLIFY),
                KernelLatexParser.parse("x")
            )
        }
        assertEquals(KernelErrorKind.UNSUPPORTED, unsupported.kind)
    }
}
