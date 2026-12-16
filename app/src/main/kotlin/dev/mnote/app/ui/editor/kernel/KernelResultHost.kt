package dev.mnote.app.ui.editor.kernel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import dev.mnote.app.ui.editor.EditorUiState
import dev.mnote.app.ui.editor.EditorViewModel
import dev.mnote.app.ui.editor.math.MathBlockDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun KernelResultHost(state: EditorUiState, viewModel: EditorViewModel) {
    val pending = state.pendingKernelResult ?: return
    val exportConfig = remember {
        LatexConfig(
            fontSize = 20.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )
    }
    val exporter = rememberLatexExporter(exportConfig)
    LaunchedEffect(pending) {
        val result = withContext(Dispatchers.Default) {
            runCatching {
                exporter.exportSvg(
                    pending.latex,
                    exportConfig,
                    SvgExportConfig(
                        scale = 1f,
                        transparentBackground = true,
                        textMode = SvgTextMode.PATH
                    )
                )
            }.getOrNull()
        }
        if (result == null) {
            viewModel.failKernelResult(pending)
        } else {
            viewModel.applyKernelResult(
                pending,
                MathBlockDraft(
                    latex = pending.latex,
                    svg = result.svg,
                    svgWidth = result.width.toFloat(),
                    svgHeight = result.height.toFloat()
                )
            )
        }
    }
}
