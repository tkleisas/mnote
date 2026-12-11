package dev.mnote.core.kernel.symja

import dev.mnote.core.kernel.KernelCapabilities
import dev.mnote.core.kernel.KernelError
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.kernel.MathKernel
import java.io.StringWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.matheclipse.core.eval.ExprEvaluator
import org.matheclipse.core.eval.TeXUtilities
import org.matheclipse.core.form.tex.TeXParser
import org.matheclipse.core.interfaces.IExpr

/**
 * Spike adapter for Symja. It is intentionally not a dependency of the app yet;
 * the module exists to evaluate LaTeX input, result quality, and runtime size.
 *
 * Symja's evaluator is stateful and must be serialized by KernelJobCoordinator.
 */
class SymjaMathKernel(private val dispatcher: CoroutineDispatcher = Dispatchers.Default) : MathKernel {
    override val id: String = "symja"

    private val evaluator = ExprEvaluator()
    private val capabilities = KernelCapabilities(
        operations = KernelOperation.entries.toSet() -
            setOf(KernelOperation.PLOT_2D, KernelOperation.PLOT_3D),
        supportsSteps = false,
        supportsPlots = false,
        maxInputChars = MAX_INPUT_CHARS
    )

    override suspend fun capabilities(): KernelCapabilities = capabilities

    @Suppress("CyclomaticComplexMethod", "LongMethod", "TooGenericExceptionCaught")
    override suspend fun execute(request: KernelRequest): KernelResult = withContext(dispatcher) {
        if (request.latex.length > MAX_INPUT_CHARS) {
            return@withContext failure(
                request.id,
                KernelErrorKind.INVALID_INPUT,
                "Expression exceeds the kernel input limit"
            )
        }
        if (!capabilities.supports(request.operation)) {
            return@withContext failure(
                request.id,
                KernelErrorKind.UNSUPPORTED,
                "Symja adapter does not expose ${request.operation} yet"
            )
        }
        try {
            val expression = TeXParser.convert(request.latex)
                ?.toString()
                ?.takeIf { it.isNotBlank() && !it.contains("Null") }
                ?: return@withContext failure(
                    request.id,
                    KernelErrorKind.INVALID_INPUT,
                    "Could not parse LaTeX expression"
                )
            val command = when (request.operation) {
                KernelOperation.SIMPLIFY -> "Simplify($expression)"

                KernelOperation.EXPAND -> "Expand($expression)"

                KernelOperation.FACTOR -> "Factor($expression)"

                KernelOperation.SOLVE -> "Solve($expression, ${request.variable})"

                KernelOperation.DIFFERENTIATE -> "D($expression, ${request.variable})"

                KernelOperation.INTEGRATE -> "Integrate($expression, ${request.variable})"

                KernelOperation.EVALUATE -> "N($expression)"

                KernelOperation.PLOT_2D,
                KernelOperation.PLOT_3D -> return@withContext failure(
                    request.id,
                    KernelErrorKind.UNSUPPORTED,
                    "Plot extraction is not implemented in the Symja adapter"
                )
            }
            val result = evaluator.eval(command)
            if (result.toString().contains("Null")) {
                return@withContext failure(
                    request.id,
                    KernelErrorKind.INVALID_INPUT,
                    "Could not parse LaTeX expression"
                )
            }
            KernelResult.Success(
                requestId = request.id,
                latex = toLatex(result) ?: result.toString(),
                numeric = runCatching { evaluator.evalf(result) }.getOrNull(),
                ast = result.toString()
            )
        } catch (error: Throwable) {
            failure(
                request.id,
                KernelErrorKind.INVALID_INPUT,
                error.message ?: "Symja could not evaluate the expression"
            )
        }
    }

    private fun toLatex(expression: IExpr): String? = runCatching {
        val writer = StringWriter()
        val tex = TeXUtilities(evaluator.evalEngine, false)
        if (tex.toTeX(expression, writer)) writer.toString() else null
    }.getOrNull()

    private fun failure(requestId: String, kind: KernelErrorKind, message: String): KernelResult.Failure =
        KernelResult.Failure(
            requestId,
            KernelError(kind, message)
        )

    companion object {
        private const val MAX_INPUT_CHARS = 8192
    }
}
