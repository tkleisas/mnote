@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "SwallowedException",
    "TooGenericExceptionCaught"
)

package dev.mnote.app.ui.editor.formula

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
    val currentPage by rememberUpdatedState(page)
    LaunchedEffect(page.id, enabled) {
        viewModel.formulaCandidates.collectLatest { candidate ->
            val activePage = currentPage ?: return@collectLatest
            if (candidate.pageId != activePage.id) return@collectLatest
            if (!viewModel.isFormulaCandidateCurrent(candidate.id)) return@collectLatest
            Log.d(TAG, "candidate ${candidate.id}: ${candidate.strokeIds.size} strokes")
            val result = withContext(recognitionDispatcher) {
                if (!recognitionService.isModelInstalled()) {
                    Log.w(TAG, "recognition model is not installed")
                    return@withContext FormulaRecognitionResult.MissingModel(candidate.id)
                }
                val bitmap = FormulaCandidateRasterizer.render(activePage, candidate)
                if (bitmap == null) {
                    Log.w(TAG, "rasterizer produced no bitmap for candidate ${candidate.id}")
                    return@withContext FormulaRecognitionResult.Failed(candidate.id)
                }
                val latex = try {
                    recognitionService.recognize(bitmap)
                } catch (error: Exception) {
                    Log.e(TAG, "recognition failed for candidate ${candidate.id}", error)
                    bitmap.recycle()
                    return@withContext FormulaRecognitionResult.Failed(candidate.id)
                }
                if (latex.isBlank()) {
                    Log.w(TAG, "recognizer returned blank LaTeX for candidate ${candidate.id}")
                    bitmap.recycle()
                    return@withContext FormulaRecognitionResult.NoText(candidate.id)
                }
                Log.d(TAG, "candidate ${candidate.id} recognized as: $latex")
                val sampleId = viewModel.recordFormulaSample(bitmap, latex)
                bitmap.recycle()
                val svg = try {
                    exporter.exportSvg(
                        latex,
                        exportConfig,
                        SvgExportConfig(
                            scale = 1f,
                            transparentBackground = true,
                            textMode = SvgTextMode.PATH
                        )
                    )
                } catch (error: Exception) {
                    Log.e(TAG, "SVG export failed for candidate ${candidate.id}", error)
                    null
                }
                if (svg == null) {
                    Log.w(TAG, "no SVG for candidate ${candidate.id}, LaTeX: $latex")
                    return@withContext FormulaRecognitionResult.Failed(candidate.id)
                }
                FormulaRecognitionResult.Recognized(
                    candidateId = candidate.id,
                    latex = latex,
                    svg = svg.svg,
                    svgWidth = svg.width.toFloat(),
                    svgHeight = svg.height.toFloat(),
                    sampleId = sampleId
                )
            }
            if (!viewModel.isFormulaCandidateCurrent(candidate.id)) {
                Log.d(TAG, "discarding stale result for candidate ${candidate.id}")
                return@collectLatest
            }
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

private const val TAG = "MnoteFormula"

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
