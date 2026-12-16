package dev.mnote.app.kernel

import dev.mnote.app.settings.KernelSettings
import dev.mnote.core.kernel.KernelCapabilities
import dev.mnote.core.kernel.KernelError
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelJobCoordinator
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.MathKernel
import dev.mnote.core.kernel.symja.SymjaMathKernel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

data class KernelDiagnosticReport(
    val available: Boolean,
    val adapterId: String? = null,
    val operations: Set<KernelOperation> = emptySet(),
    val supportsPlots: Boolean = false,
    val supportsSteps: Boolean = false,
    val offlineOnly: Boolean = true,
    val latencyMillis: Long? = null,
    val resultLatex: String? = null,
    val errorKind: KernelErrorKind? = null,
    val message: String? = null
)

/**
 * Optional on-device kernel boundary. The kernel is constructed lazily only
 * after the user explicitly enables it and grants consent. No network transport
 * is configured: all requests stay on this device and offline.
 */
class KernelService(
    private val kernelFactory: () -> MathKernel = { SymjaMathKernel() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private var coordinator: KernelJobCoordinator? = null

    @Synchronized
    private fun coordinator(): KernelJobCoordinator =
        coordinator ?: KernelJobCoordinator(kernelFactory(), dispatcher).also { coordinator = it }

    @Synchronized
    fun reset() {
        coordinator = null
    }

    suspend fun execute(request: KernelRequest, settings: KernelSettings): KernelResult {
        if (!settings.active) {
            return KernelResult.Failure(
                request.id,
                KernelError(KernelErrorKind.UNAVAILABLE, "Math kernel is disabled")
            )
        }
        return coordinator().execute(request)
    }

    suspend fun capabilities(settings: KernelSettings): KernelCapabilities? {
        if (!settings.active) return null
        return coordinator().capabilities()
    }

    @Suppress("TooGenericExceptionCaught")
    suspend fun diagnostics(settings: KernelSettings): KernelDiagnosticReport {
        if (!settings.active) {
            return KernelDiagnosticReport(
                available = false,
                offlineOnly = true,
                errorKind = KernelErrorKind.UNAVAILABLE,
                message = "Math kernel is disabled"
            )
        }
        val startedAt = System.nanoTime()
        return try {
            val coordinator = coordinator()
            val capabilities = coordinator.capabilities()
            val result = coordinator.execute(
                KernelRequest(
                    id = DIAGNOSTIC_REQUEST_ID,
                    operation = KernelOperation.SIMPLIFY,
                    latex = DIAGNOSTIC_EXPRESSION
                )
            )
            val latency = (System.nanoTime() - startedAt) / NANOS_PER_MILLI
            when (result) {
                is KernelResult.Success -> KernelDiagnosticReport(
                    available = true,
                    adapterId = coordinator.kernelId,
                    operations = capabilities.operations,
                    supportsPlots = capabilities.supportsPlots,
                    supportsSteps = capabilities.supportsSteps,
                    offlineOnly = true,
                    latencyMillis = latency,
                    resultLatex = result.latex
                )

                is KernelResult.Failure -> KernelDiagnosticReport(
                    available = true,
                    adapterId = coordinator.kernelId,
                    operations = capabilities.operations,
                    supportsPlots = capabilities.supportsPlots,
                    supportsSteps = capabilities.supportsSteps,
                    offlineOnly = true,
                    latencyMillis = latency,
                    errorKind = result.error.kind,
                    message = result.error.message
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            KernelDiagnosticReport(
                available = false,
                offlineOnly = true,
                errorKind = KernelErrorKind.INTERNAL,
                message = error.message ?: "Kernel diagnostic failed"
            )
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val DIAGNOSTIC_REQUEST_ID = "kernel-diagnostic"
        const val DIAGNOSTIC_EXPRESSION = "\\frac{x^2-1}{x-1}"
    }
}
