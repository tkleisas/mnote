package dev.mnote.core.kernel

import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class KernelJobCoordinatorTest {
    private val request = KernelRequest("request-1", KernelOperation.SIMPLIFY, "x+x")

    @Test
    fun `serializes concurrent requests through one kernel`() = runBlocking {
        val active = AtomicInteger()
        val maximum = AtomicInteger()
        val kernel = object : MathKernel {
            override val id = "serial"
            override suspend fun capabilities() = MockMathKernel.DEFAULT_CAPABILITIES
            override suspend fun execute(request: KernelRequest): KernelResult {
                val current = active.incrementAndGet()
                maximum.updateAndGet { maxOf(it, current) }
                delay(20)
                active.decrementAndGet()
                return KernelResult.Success(request.id, latex = request.latex)
            }
        }
        val coordinator = KernelJobCoordinator(kernel)

        val first = coordinator.execute(request)
        val second = coordinator.execute(request.copy(id = "request-2"))

        assertIs<KernelResult.Success>(first)
        assertIs<KernelResult.Success>(second)
        assertEquals(1, maximum.get())
    }

    @Test
    fun `timeout is converted into an explicit result`() = runBlocking {
        val kernel = object : MathKernel {
            override val id = "slow"
            override suspend fun capabilities() = MockMathKernel.DEFAULT_CAPABILITIES
            override suspend fun execute(request: KernelRequest): KernelResult {
                delay(500)
                return KernelResult.Success(request.id)
            }
        }
        val coordinator = KernelJobCoordinator(kernel)

        val result = assertIs<KernelResult.Failure>(coordinator.execute(request, timeoutMillis = 20))

        assertEquals(KernelErrorKind.TIMEOUT, result.error.kind)
    }

    @Test
    fun `kernel exceptions become internal failures`() = runBlocking {
        val kernel = object : MathKernel {
            override val id = "broken"
            override suspend fun capabilities() = MockMathKernel.DEFAULT_CAPABILITIES
            override suspend fun execute(request: KernelRequest): KernelResult = error("boom")
        }
        val coordinator = KernelJobCoordinator(kernel)

        val result = assertIs<KernelResult.Failure>(coordinator.execute(request))

        assertEquals(KernelErrorKind.INTERNAL, result.error.kind)
        assertTrue(result.error.message.isNotBlank())
    }

    @Test
    fun `capabilities and cancellation are forwarded`() = runBlocking {
        var cancelled = ""
        val kernel = object : MathKernel {
            override val id = "forward"
            override suspend fun capabilities() = MockMathKernel.DEFAULT_CAPABILITIES
            override suspend fun execute(request: KernelRequest) = KernelResult.Success(request.id)
            override fun cancel(requestId: String) {
                cancelled = requestId
            }
        }
        val coordinator = KernelJobCoordinator(kernel)

        assertEquals("forward", coordinator.kernelId)
        assertEquals(
            KernelOperation.entries.toSet(),
            coordinator.capabilities().operations
        )
        coordinator.cancel("request-9")
        assertEquals("request-9", cancelled)
    }
}
