@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import dev.mnote.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val quickSymbols = listOf(
    "\\frac{a}{b}",
    "x^{2}",
    "\\sqrt{x}",
    "\\alpha",
    "\\beta",
    "\\pi",
    "\\int_{a}^{b}",
    "\\sum_{n=1}^{\\infty}"
)

@Suppress("LongMethod")
@Composable
fun MathBlockDialog(
    initialLatex: String,
    editing: Boolean,
    onConfirm: (MathBlockDraft) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var latex by rememberSaveable(initialLatex) { mutableStateOf(initialLatex) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val config = remember {
        LatexConfig(
            fontSize = 20.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )
    }
    val exporter = rememberLatexExporter(config)
    val renderError = stringResource(R.string.math_render_error)

    fun submit() {
        if (latex.isBlank() || exporting) return
        exporting = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                exporter.exportSvg(
                    latex,
                    config,
                    SvgExportConfig(
                        scale = 1f,
                        transparentBackground = true,
                        textMode = SvgTextMode.PATH
                    )
                )
            }
            exporting = false
            if (result == null) {
                error = renderError
            } else {
                onConfirm(
                    MathBlockDraft(
                        latex = latex,
                        svg = result.svg,
                        svgWidth = result.width.toFloat(),
                        svgHeight = result.height.toFloat()
                    )
                )
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.math_block_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = latex,
                    onValueChange = { latex = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.math_latex_label)) },
                    minLines = 3
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickSymbols.forEach { symbol ->
                        TextButton(onClick = { latex += symbol }) {
                            Text(symbol)
                        }
                    }
                }
                Card(
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.math_preview),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF555555)
                        )
                        if (latex.isBlank()) {
                            Text(
                                stringResource(R.string.math_preview_empty),
                                color = Color(0xFF666666)
                            )
                        } else {
                            Latex(latex = latex, config = config)
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = latex.isNotBlank() && !exporting) {
                Text(
                    stringResource(
                        if (editing) R.string.math_update else R.string.math_insert
                    )
                )
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.math_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
