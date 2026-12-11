package dev.mnote.core.kernel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Serializes kernel work and turns timeouts into explicit results. Cancellation
 * of the caller is propagated so structured concurrency remains intact.
 */
class KernelJobCoordinator(
    private val kernel: MathKernel,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val defaultTimeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS
) {
    init {
        require(defaultTimeoutMillis > 0) { "Kernel timeout must be positive" }
    }

    private val mutex = Mutex()

    val kernelId: String get() = kernel.id

    suspend fun capabilities(): KernelCapabilities = kernel.capabilities()

    @Suppress("TooGenericExceptionCaught")
    suspend fun execute(request: KernelRequest, timeoutMillis: Long = defaultTimeoutMillis): KernelResult {
        require(timeoutMillis > 0) { "Kernel timeout must be positive" }
        return withTimeoutOrNull(timeoutMillis) {
            mutex.withLock {
                try {
                    withContext(dispatcher) { kernel.execute(request) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    KernelResult.Failure(
                        request.id,
                        KernelError(
                            KernelErrorKind.INTERNAL,
                            "Kernel execution failed",
                            error.message
                        )
                    )
                }
            }
        } ?: KernelResult.Failure(
            request.id,
            KernelError(
                KernelErrorKind.TIMEOUT,
                "Kernel request timed out after $timeoutMillis ms"
            )
        )
    }

    fun cancel(requestId: String) = kernel.cancel(requestId)

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 15_000L
    }
}
