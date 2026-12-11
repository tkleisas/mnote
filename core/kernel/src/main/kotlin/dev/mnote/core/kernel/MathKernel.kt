package dev.mnote.core.kernel

/**
 * Transport-independent boundary for an optional math kernel.
 *
 * Implementations may be local, an on-device sidecar, or a user-configured
 * endpoint. Notebook editing and rendering must not depend on a kernel being
 * available.
 */
interface MathKernel {
    val id: String

    suspend fun capabilities(): KernelCapabilities

    suspend fun execute(request: KernelRequest): KernelResult

    fun cancel(requestId: String) = Unit
}
