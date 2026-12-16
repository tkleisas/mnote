package dev.mnote.core.kernel

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class KernelCorpusTest {
    @Test
    fun `corpus is labelled unique and covers all required categories`() {
        assertEquals(KernelCorpus.cases.size, KernelCorpus.byId.size)
        assertEquals(
            KernelCorpusCategory.entries.toSet(),
            KernelCorpus.cases.map { it.category }.toSet()
        )
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.FRACTIONS).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.ROOTS).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.GREEK).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.POWERS).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.MATRICES).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.PIECEWISE).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.CALCULUS).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.PLOT_2D).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.PLOT_3D).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.MALFORMED).isNotEmpty())
        assertTrue(KernelCorpus.byCategory(KernelCorpusCategory.UNSUPPORTED).isNotEmpty())
        assertTrue(KernelCorpus.byOperation(KernelOperation.PLOT_2D).isNotEmpty())
        assertTrue(KernelCorpus.byOperation(KernelOperation.PLOT_3D).isNotEmpty())
        assertEquals(
            "corpus-malformed-power",
            KernelCorpus.byId.getValue("malformed-power").toRequest().id
        )
        assertEquals("x", KernelCorpus.byId.getValue("malformed-power").toRequest().variable)
        assertTrue(
            runCatching {
                KernelCorpusCase(
                    " ",
                    KernelCorpusCategory.NUMERIC,
                    KernelOperation.SIMPLIFY,
                    "x"
                )
            }.isFailure
        )
        assertTrue(
            runCatching {
                KernelCorpusCase(
                    "id",
                    KernelCorpusCategory.NUMERIC,
                    KernelOperation.SIMPLIFY,
                    " "
                )
            }.isFailure
        )
    }

    @Test
    fun `corpus expressions parse and round trip according to their labels`() {
        KernelCorpus.cases.forEach { case ->
            when (case.expectation) {
                KernelCorpusExpectation.SUCCESS -> {
                    val parsed = KernelLatexParser.parse(case.latex)
                    val rendered = KernelLatexRenderer.render(parsed)
                    assertEquals(
                        parsed,
                        KernelLatexParser.parse(rendered),
                        "case=${case.id} rendered=$rendered"
                    )
                }

                KernelCorpusExpectation.INVALID_INPUT,
                KernelCorpusExpectation.UNSUPPORTED -> {
                    val error = runCatching { KernelLatexParser.parse(case.latex) }.exceptionOrNull()
                    val syntax = assertIs<KernelSyntaxException>(error, "case=${case.id}")
                    assertEquals(
                        if (case.expectation == KernelCorpusExpectation.INVALID_INPUT) {
                            KernelErrorKind.INVALID_INPUT
                        } else {
                            KernelErrorKind.UNSUPPORTED
                        },
                        syntax.kind,
                        "case=${case.id}"
                    )
                }
            }
        }
    }

    @Test
    fun `corpus plot cases exercise 2d and 3d sampling`() {
        val parabolaCase = KernelCorpus.byId.getValue("plot2d-parabola")
        val parabola = assertIs<KernelPlot2D>(sample(parabolaCase))
        assertEquals(81, parabola.series.single().points.size)
        assertEquals(0.0, parabola.series.single().points[40].y, 1e-9)
        assertEquals(4.0, parabola.series.single().points.last().y, 1e-9)

        val sine = assertIs<KernelPlot2D>(
            sample(KernelCorpus.byId.getValue("plot2d-sine"))
        )
        assertEquals(1.0, sine.series.single().points[60].y, 1e-9)

        val rational = assertIs<KernelPlot2D>(
            sample(KernelCorpus.byId.getValue("plot2d-rational"))
        )
        assertTrue(rational.series.size >= 2)

        val sqrt = assertIs<KernelPlot2D>(
            sample(KernelCorpus.byId.getValue("plot2d-sqrt"))
        )
        assertEquals(33, sqrt.series.single().points.size)

        val product = assertIs<KernelPlot2D>(
            sample(KernelCorpus.byId.getValue("plot2d-trig-product"))
        )
        assertTrue(product.series.single().points.isNotEmpty())

        val paraboloid = assertIs<KernelPlot3D>(
            sample(KernelCorpus.byId.getValue("plot3d-paraboloid"))
        )
        val surface = paraboloid.surfaces.single()
        assertEquals(25, surface.xValues.size)
        assertEquals(2.0, surface.zValues.first().first()!!, 1e-9)
        assertEquals(0.0, surface.zValues[12][12]!!, 1e-9)

        val saddle = assertIs<KernelPlot3D>(
            sample(KernelCorpus.byId.getValue("plot3d-saddle"))
        )
        assertEquals(0.0, saddle.surfaces.single().zValues[12][12]!!, 1e-9)
        assertNotNull(sample(KernelCorpus.byId.getValue("plot3d-ripple")))

        val dome = assertIs<KernelPlot3D>(
            sample(KernelCorpus.byId.getValue("plot3d-dome"))
        ).surfaces.single()
        assertNull(dome.zValues.first().first())
        assertEquals(1.0, dome.zValues[12][12]!!, 1e-9)
    }

    @Test
    fun `mock kernel executes every corpus case as labelled`() = runBlocking {
        val kernel = MockMathKernel()
        KernelCorpus.cases.forEach { case ->
            val result = kernel.execute(case.toRequest())
            when (case.expectation) {
                KernelCorpusExpectation.SUCCESS -> {
                    val success = assertIs<KernelResult.Success>(result, "case=${case.id}")
                    assertNotNull(success.ast, "case=${case.id}")
                    if (case.operation == KernelOperation.PLOT_2D) {
                        assertIs<KernelPlot2D>(success.plot, "case=${case.id}")
                    }
                    if (case.operation == KernelOperation.PLOT_3D) {
                        assertIs<KernelPlot3D>(success.plot, "case=${case.id}")
                    }
                    case.expectedNumeric?.let { expected ->
                        val numeric = assertNotNull(success.numeric, "case=${case.id}")
                        assertEquals(
                            expected,
                            numeric,
                            case.numericTolerance,
                            "case=${case.id}"
                        )
                    }
                }

                KernelCorpusExpectation.INVALID_INPUT -> {
                    val failure = assertIs<KernelResult.Failure>(result, "case=${case.id}")
                    assertEquals(KernelErrorKind.INVALID_INPUT, failure.error.kind, "case=${case.id}")
                }

                KernelCorpusExpectation.UNSUPPORTED -> {
                    val failure = assertIs<KernelResult.Failure>(result, "case=${case.id}")
                    assertEquals(KernelErrorKind.UNSUPPORTED, failure.error.kind, "case=${case.id}")
                }
            }
        }
    }

    private fun sample(case: KernelCorpusCase): KernelPlot {
        val request = case.toRequest()
        return KernelPlotSampler.sampleRequest(
            request,
            KernelLatexParser.parse(case.latex)
        )
    }
}
