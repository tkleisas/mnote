package dev.mnote.core.kernel.symja

import dev.mnote.core.kernel.KernelCorpus
import dev.mnote.core.kernel.KernelCorpusExpectation
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelPlot2D
import dev.mnote.core.kernel.KernelPlot3D
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class SymjaMathKernelTest {
    private val kernel = SymjaMathKernel()

    @Test
    fun `advertises the supported symbolic operations`() = runBlocking {
        val capabilities = kernel.capabilities()

        assertEquals("symja", kernel.id)
        assertTrue(capabilities.supports(KernelOperation.SIMPLIFY))
        assertTrue(capabilities.supports(KernelOperation.SOLVE))
        assertTrue(capabilities.supportsPlots)
        assertTrue(!capabilities.supportsSteps)
    }

    @Test
    fun `simplifies a rational expression`() = runBlocking {
        val result = success(KernelOperation.SIMPLIFY, "\\frac{x^2-1}{x-1}")

        assertTrue(result.latex.orEmpty().isNotBlank())
        assertTrue(result.ast.orEmpty().contains("x"))
    }

    @Test
    fun `differentiates and integrates a polynomial`() = runBlocking {
        val derivative = success(KernelOperation.DIFFERENTIATE, "x^2")
        val integral = success(KernelOperation.INTEGRATE, "x")

        assertTrue(derivative.latex.orEmpty().contains("2"))
        assertTrue(derivative.latex.orEmpty().contains("x"))
        assertTrue(integral.latex.orEmpty().contains("x"))
    }

    @Test
    fun `solves and factors an expression`() = runBlocking {
        val solved = success(KernelOperation.SOLVE, "x^2-1=0")
        val factored = success(KernelOperation.FACTOR, "x^2-1")

        assertTrue(solved.latex.orEmpty().contains("x"))
        assertTrue(factored.latex.orEmpty().contains("x"))
    }

    @Test
    fun `evaluates numeric expressions`() = runBlocking {
        val result = success(KernelOperation.EVALUATE, "\\frac{1}{2}")

        assertEquals(0.5, result.numeric ?: Double.NaN, 0.0001)
    }

    @Test
    fun `malformed input fails without crashing`() = runBlocking {
        val result = kernel.execute(KernelRequest("bad", KernelOperation.SIMPLIFY, "x +"))
        println("malformed result=$result")
    }

    @Test
    fun `shared corpus success cases pass through the adapter`() = runBlocking {
        val capabilities = kernel.capabilities()
        var checked = 0
        KernelCorpus.cases.forEach { case ->
            if (case.expectation != KernelCorpusExpectation.SUCCESS) return@forEach
            check(capabilities.supports(case.operation)) { "Missing ${case.operation}" }
            val result = kernel.execute(case.toRequest("symja"))
            val success = assertIs<KernelResult.Success>(result, "case=${case.id} result=$result")
            assertTrue(success.latex.orEmpty().isNotBlank(), "case=${case.id}")
            case.expectedNumeric?.let { expected ->
                val numeric = success.numeric
                assertTrue(numeric != null, "case=${case.id} missing numeric")
                assertTrue(
                    kotlin.math.abs(numeric - expected) <= case.numericTolerance,
                    "case=${case.id} expected=$expected actual=$numeric"
                )
            }
            if (case.operation == KernelOperation.PLOT_2D) {
                assertIs<KernelPlot2D>(success.plot, "case=${case.id}")
            }
            if (case.operation == KernelOperation.PLOT_3D) {
                assertIs<KernelPlot3D>(success.plot, "case=${case.id}")
            }
            checked++
        }
        assertTrue(checked >= 20)
    }

    @Test
    fun `shared corpus malformed and unsupported cases fail with explicit kinds`() = runBlocking {
        KernelCorpus.cases.filter { it.expectation != KernelCorpusExpectation.SUCCESS }.forEach { case ->
            val result = kernel.execute(case.toRequest("symja"))
            val failure = assertIs<KernelResult.Failure>(result, "case=${case.id} result=$result")
            val expected = if (case.expectation == KernelCorpusExpectation.INVALID_INPUT) {
                KernelErrorKind.INVALID_INPUT
            } else {
                KernelErrorKind.UNSUPPORTED
            }
            assertEquals(expected, failure.error.kind, "case=${case.id} error=${failure.error}")
        }
    }

    private suspend fun success(operation: KernelOperation, latex: String): KernelResult.Success =
        assertIs<KernelResult.Success>(
            kernel.execute(KernelRequest(operation.name, operation, latex))
        )
}
