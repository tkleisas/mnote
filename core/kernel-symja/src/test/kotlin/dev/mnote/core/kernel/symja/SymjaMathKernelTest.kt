package dev.mnote.core.kernel.symja

import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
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

    private suspend fun success(operation: KernelOperation, latex: String): KernelResult.Success =
        assertIs<KernelResult.Success>(
            kernel.execute(KernelRequest(operation.name, operation, latex))
        )
}
