package dev.mnote.core.kernel

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MockMathKernelTest {
    private val request = KernelRequest("request-1", KernelOperation.SIMPLIFY, "x+x")

    @Test
    fun `default kernel exposes every operation and returns a result`() = runTest {
        val kernel = MockMathKernel()
        val capabilities = kernel.capabilities()

        assertEquals(KernelOperation.entries.toSet(), capabilities.operations)
        assertTrue(capabilities.supportsSteps)
        assertTrue(capabilities.supportsPlots)

        val result = assertIs<KernelResult.Success>(kernel.execute(request))
        assertEquals("request-1", result.requestId)
        assertEquals("x+x", result.latex)
        assertEquals(listOf(KernelStep("Input", "x+x")), result.steps)
        assertNull(result.numeric)
    }

    @Test
    fun `numeric evaluation is returned when the expression is a number`() = runTest {
        val kernel = MockMathKernel()

        val result = assertIs<KernelResult.Success>(
            kernel.execute(request.copy(operation = KernelOperation.EVALUATE, latex = "2.5"))
        )

        assertEquals(2.5, result.numeric)
    }

    @Test
    fun `unsupported operations return an explicit failure`() = runTest {
        val kernel = MockMathKernel(
            capabilities = KernelCapabilities(
                operations = setOf(KernelOperation.SIMPLIFY),
                supportsSteps = false
            )
        )

        val result = assertIs<KernelResult.Failure>(
            kernel.execute(request.copy(operation = KernelOperation.SOLVE))
        )

        assertEquals(KernelErrorKind.UNSUPPORTED, result.error.kind)
        assertEquals(emptyList(), (kernel.execute(request) as KernelResult.Success).steps)
    }

    @Test
    fun `oversized input is rejected before execution`() = runTest {
        val kernel = MockMathKernel(
            capabilities = KernelCapabilities(
                operations = setOf(KernelOperation.SIMPLIFY),
                maxInputChars = 2
            )
        )

        val result = assertIs<KernelResult.Failure>(kernel.execute(request))

        assertEquals(KernelErrorKind.INVALID_INPUT, result.error.kind)
    }

    @Test
    fun `request validation rejects blank values`() {
        val blankId = runCatching { KernelRequest(" ", KernelOperation.SIMPLIFY, "x") }
        val blankLatex = runCatching { KernelRequest("id", KernelOperation.SIMPLIFY, " ") }
        val invalidLimit = runCatching {
            KernelCapabilities(operations = emptySet(), maxInputChars = 0)
        }

        assertTrue(blankId.isFailure)
        assertTrue(blankLatex.isFailure)
        assertTrue(invalidLimit.isFailure)
    }
}
