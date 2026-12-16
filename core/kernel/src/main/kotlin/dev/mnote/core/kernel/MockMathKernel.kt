package dev.mnote.core.kernel

class MockMathKernel(
    override val id: String = "mock",
    private val capabilities: KernelCapabilities = DEFAULT_CAPABILITIES
) : MathKernel {
    override suspend fun capabilities(): KernelCapabilities = capabilities

    @Suppress("LongMethod", "ReturnCount")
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
        val expression = try {
            KernelLatexParser.parse(request.latex)
        } catch (error: KernelSyntaxException) {
            return KernelResult.Failure(
                request.id,
                KernelError(error.kind, error.message ?: "Invalid kernel expression", error.message)
            )
        }
        val plot = if (
            request.operation == KernelOperation.PLOT_2D ||
            request.operation == KernelOperation.PLOT_3D
        ) {
            try {
                KernelPlotSampler.sampleRequest(request, expression)
            } catch (error: KernelSyntaxException) {
                return KernelResult.Failure(
                    request.id,
                    KernelError(error.kind, error.message ?: "Invalid plot request", error.message)
                )
            } catch (error: IllegalArgumentException) {
                return KernelResult.Failure(
                    request.id,
                    KernelError(
                        KernelErrorKind.INVALID_INPUT,
                        error.message ?: "Invalid plot request",
                        error.message
                    )
                )
            }
        } else {
            null
        }
        return KernelResult.Success(
            requestId = request.id,
            latex = request.latex,
            numeric = if (plot == null) expression.evaluate() else null,
            steps = if (capabilities.supportsSteps) {
                listOf(KernelStep("Input", request.latex))
            } else {
                emptyList()
            },
            plot = plot,
            ast = KernelLatexRenderer.render(expression)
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
