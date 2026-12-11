package dev.mnote.core.kernel

class MockMathKernel(
    override val id: String = "mock",
    private val capabilities: KernelCapabilities = DEFAULT_CAPABILITIES
) : MathKernel {
    override suspend fun capabilities(): KernelCapabilities = capabilities

    @Suppress("ReturnCount")
    override suspend fun execute(request: KernelRequest): KernelResult {
        if (request.latex.length > capabilities.maxInputChars) {
            return KernelResult.Failure(
                request.id,
                KernelError(
                    KernelErrorKind.INVALID_INPUT,
                    "Expression exceeds the kernel input limit"
                )
            )
        }
        if (!capabilities.supports(request.operation)) {
            return KernelResult.Failure(
                request.id,
                KernelError(
                    KernelErrorKind.UNSUPPORTED,
                    "Kernel does not support ${request.operation}"
                )
            )
        }
        val numeric = request.latex.trim().toDoubleOrNull()
        return KernelResult.Success(
            requestId = request.id,
            latex = request.latex,
            numeric = numeric,
            steps = if (capabilities.supportsSteps) {
                listOf(KernelStep("Input", request.latex))
            } else {
                emptyList()
            }
        )
    }

    companion object {
        val DEFAULT_CAPABILITIES = KernelCapabilities(
            operations = KernelOperation.entries.toSet(),
            supportsSteps = true,
            supportsPlots = true
        )
    }
}
