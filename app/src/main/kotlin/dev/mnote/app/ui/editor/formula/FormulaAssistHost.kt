@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "SwallowedException",
    "TooGenericExceptionCaught"
)

package dev.mnote.app.ui.editor.formula

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.ui.editor.EditorViewModel
import dev.mnote.core.model.Page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/**
 * Runs the recognizer and LaTeX-to-SVG export outside the editor view model so
 * the Compose exporter can be reused without blocking ink.
 */
@Composable
internal fun FormulaAssistHost(
    viewModel: EditorViewModel,
    page: Page?,
    enabled: Boolean,
    recognitionService: MathRecognitionService
) {
    if (!enabled || page == null) return
    val exportConfig = remember {
        LatexConfig(
            fontSize = 20.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )
    }
    val exporter = rememberLatexExporter(exportConfig)
    val recognitionDispatcher = remember {
        Dispatchers.Default.limitedParallelism(1)
    }
    LaunchedEffect(page.id, enabled) {
        viewModel.formulaCandidates.collectLatest { candidate ->
            if (candidate.pageId != page.id) return@collectLatest
            if (!viewModel.isFormulaCandidateCurrent(candidate.id)) return@collectLatest
            val result = withContext(recognitionDispatcher) {
                if (!recognitionService.isModelInstalled()) {
                    return@withContext FormulaRecognitionResult.MissingModel(candidate.id)
                }
                val bitmap = FormulaCandidateRasterizer.render(page, candidate)
                    ?: return@withContext FormulaRecognitionResult.Failed(candidate.id)
                val latex = try {
                    recognitionService.recognize(bitmap)
                } catch (error: Exception) {
                    bitmap.recycle()
                    return@withContext FormulaRecognitionResult.Failed(candidate.id)
                }
                if (latex.isBlank()) {
                    bitmap.recycle()
                    return@withContext FormulaRecognitionResult.NoText(candidate.id)
                }
                val sampleId = viewModel.recordFormulaSample(bitmap, latex)
                bitmap.recycle()
                val svg = runCatching {
                    exporter.exportSvg(
                        latex,
                        exportConfig,
                        SvgExportConfig(
                            scale = 1f,
                            transparentBackground = true,
                            textMode = SvgTextMode.PATH
                        )
                    )
                }.getOrNull() ?: return@withContext FormulaRecognitionResult.Failed(
                    candidate.id
                )
                FormulaRecognitionResult.Recognized(
                    candidateId = candidate.id,
                    latex = latex,
                    svg = svg.svg,
                    svgWidth = svg.width.toFloat(),
                    svgHeight = svg.height.toFloat(),
                    sampleId = sampleId
                )
            }
            if (!viewModel.isFormulaCandidateCurrent(candidate.id)) return@collectLatest
            when (result) {
                is FormulaRecognitionResult.Recognized -> viewModel.onFormulaRecognitionResult(
                    result.candidateId,
                    result.latex,
                    result.svg,
                    result.svgWidth,
                    result.svgHeight,
                    result.sampleId
                )

                is FormulaRecognitionResult.MissingModel -> viewModel.onFormulaRecognitionFailed(
                    result.candidateId,
                    FormulaAssistNotice.MODEL_MISSING
                )

                is FormulaRecognitionResult.NoText -> viewModel.onFormulaRecognitionFailed(
                    result.candidateId,
                    FormulaAssistNotice.NO_TEXT
                )

                is FormulaRecognitionResult.Failed -> viewModel.onFormulaRecognitionFailed(
                    result.candidateId,
                    FormulaAssistNotice.RECOGNITION_FAILED
                )
            }
        }
    }
}

private sealed interface FormulaRecognitionResult {
    data class Recognized(
        val candidateId: Long,
        val latex: String,
        val svg: String,
        val svgWidth: Float,
        val svgHeight: Float,
        val sampleId: String?
    ) : FormulaRecognitionResult

    data class MissingModel(val candidateId: Long) : FormulaRecognitionResult

    data class NoText(val candidateId: Long) : FormulaRecognitionResult

    data class Failed(val candidateId: Long) : FormulaRecognitionResult
}
