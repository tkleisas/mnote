package dev.mnote.app.kernel

import dev.mnote.app.settings.KernelSettings
import dev.mnote.core.kernel.KernelError
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.MathKernel
import dev.mnote.core.kernel.MockMathKernel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test

class KernelServiceTest {
    private val request = KernelRequest("r1", KernelOperation.SIMPLIFY, "x+x")
    private val active = KernelSettings(enabled = true, consentGranted = true)

    @Test
    fun `disabled or unconsented kernel is unavailable and never constructs runtime`() = runTest {
        var factoryCalls = 0
        val service = KernelService(
            kernelFactory = {
                factoryCalls++
                MockMathKernel(id = "fake")
            },
            dispatcher = Dispatchers.Unconfined
        )

        val disabled = assertIs<KernelResult.Failure>(
            service.execute(request, KernelSettings())
        )
        assertEquals(KernelErrorKind.UNAVAILABLE, disabled.error.kind)
        assertNull(service.capabilities(KernelSettings()))

        val unconsented = KernelSettings(enabled = true, consentGranted = false)
        val report = service.diagnostics(unconsented)
        assertFalse(report.available)
        assertEquals(KernelErrorKind.UNAVAILABLE, report.errorKind)
        assertTrue(report.offlineOnly)
        assertNull(service.capabilities(unconsented))
        assertEquals(0, factoryCalls)
    }

    @Test
    fun `enabled kernel is lazy reused and reset`() = runTest {
        var factoryCalls = 0
        val service = KernelService(
            kernelFactory = {
                factoryCalls++
                MockMathKernel(id = "fake")
            },
            dispatcher = Dispatchers.Unconfined
        )

        assertEquals(0, factoryCalls)
        assertTrue(service.execute(request, active) is KernelResult.Success)
        assertTrue(service.execute(request.copy(id = "r2"), active) is KernelResult.Success)
        val capabilities = assertNotNull(service.capabilities(active))
        assertTrue(capabilities.supportsPlots)
        assertEquals(1, factoryCalls)

        service.reset()
        assertTrue(service.execute(request.copy(id = "r3"), active) is KernelResult.Success)
        assertEquals(2, factoryCalls)
    }

    @Test
    fun `diagnostic reports adapter capabilities latency and sample result`() = runTest {
        val service = KernelService(
            kernelFactory = { MockMathKernel(id = "fake") },
            dispatcher = Dispatchers.Unconfined
        )

        val report = service.diagnostics(active)

        assertTrue(report.available)
        assertEquals("fake", report.adapterId)
        assertEquals(KernelOperation.entries.toSet(), report.operations)
        assertTrue(report.supportsPlots)
        assertTrue(report.offlineOnly)
        assertNotNull(report.latencyMillis)
        assertNotNull(report.resultLatex)
        assertNull(report.errorKind)
    }

    @Test
    fun `diagnostic surfaces kernel failure and factory failure`() = runTest {
        val failingKernel = object : MathKernel {
            override val id = "failing"
            override suspend fun capabilities() = MockMathKernel.DEFAULT_CAPABILITIES
            override suspend fun execute(request: KernelRequest) = KernelResult.Failure(
                request.id,
                KernelError(KernelErrorKind.INVALID_INPUT, "bad input")
            )
        }
        val failureReport = KernelService(
            kernelFactory = { failingKernel },
            dispatcher = Dispatchers.Unconfined
        ).diagnostics(active)
        assertTrue(failureReport.available)
        assertEquals("failing", failureReport.adapterId)
        assertEquals(KernelErrorKind.INVALID_INPUT, failureReport.errorKind)
        assertEquals("bad input", failureReport.message)

        val broken = KernelService(
            kernelFactory = { error("factory broke") },
            dispatcher = Dispatchers.Unconfined
        ).diagnostics(active)
        assertFalse(broken.available)
        assertEquals(KernelErrorKind.INTERNAL, broken.errorKind)
        assertEquals("factory broke", broken.message)
        assertTrue(broken.offlineOnly)
    }
}
