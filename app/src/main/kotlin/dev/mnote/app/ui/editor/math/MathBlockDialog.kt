@file:Suppress("CyclomaticComplexMethod", "LongMethod", "LongParameterList", "MagicNumber")

package dev.mnote.app.ui.editor.math

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hrm.latex.renderer.editor.EditorState
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import dev.mnote.app.R
import dev.mnote.app.recognition.MathImageLoader
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.ui.editor.formula.FormulaCandidateRasterizer
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.model.InkStroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Math block editor with a live preview.
 *
 * The layout is intentionally dialog-free at the edges: the editor takes half of
 * the display and the other half keeps the live formula visible. In landscape
 * the split is horizontal; in portrait it is vertical and the preview collapses
 * to a compact strip while the keyboard is open.
 */
@Composable
fun MathBlockDialog(
    initialLatex: String,
    editing: Boolean,
    initialMode: MathEditorMode = MathEditorMode.VISUAL,
    recognitionService: MathRecognitionService,
    onConfirm: (MathBlockDraft) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onPlot: (() -> Unit)? = null,
    onDeleteWithSource: (() -> Unit)? = null,
    sourceStrokes: List<InkStroke> = emptyList(),
    onConfirmReRecognized: ((MathBlockDraft) -> Unit)? = null,
    kernelOperations: List<KernelOperation> = emptyList(),
    onKernelOperation: ((KernelOperation) -> Unit)? = null,
    isKernelResultStale: Boolean = false,
    onRecomputeResult: (() -> Unit)? = null
) {
    var mode by rememberSaveable(initialMode) {
        mutableStateOf(
            if (MathLatexSupport.hasBlockingErrors(initialLatex)) {
                MathEditorMode.LATEX
            } else {
                initialMode
            }
        )
    }
    var latex by rememberSaveable(initialLatex) { mutableStateOf(initialLatex) }
    var cursor by rememberSaveable(initialLatex) { mutableIntStateOf(initialLatex.length) }
    var error by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var sourceValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = latex,
                selection = TextRange(cursor.coerceIn(0, latex.length))
            )
        )
    }

    val editorState = remember { EditorState(latex) }
    val scope = rememberCoroutineScope()
    val exportConfig = remember {
        LatexConfig(
            fontSize = 20.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )
    }
    val exporter = rememberLatexExporter(exportConfig)
    val renderError = stringResource(R.string.math_render_error)
    val context = LocalContext.current
    val recognitionFailed = stringResource(R.string.math_recognition_failed)
    val reRecognizeFailed = stringResource(R.string.math_re_recognize_failed)
    var showModelDialog by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var downloadError by remember { mutableStateOf(false) }
    var recognizing by remember { mutableStateOf(false) }
    var recognitionNotice by remember { mutableStateOf<Int?>(null) }
    var recognitionError by remember { mutableStateOf<String?>(null) }
    var reRecognized by remember { mutableStateOf(false) }
    var modelAction by remember { mutableStateOf(ModelAction.IMAGE) }

    fun applyRecognizedText(text: String, noticeRes: Int, fromSource: Boolean) {
        editorState.updateText(text)
        editorState.moveCursorTo(text.length)
        latex = text
        cursor = text.length
        sourceValue = TextFieldValue(text, TextRange(text.length))
        mode = if (MathLatexSupport.hasBlockingErrors(text)) {
            MathEditorMode.LATEX
        } else {
            MathEditorMode.VISUAL
        }
        recognitionNotice = noticeRes
        reRecognized = fromSource
    }

    suspend fun recognizeImage(uri: Uri) {
        if (recognizing) return
        recognizing = true
        recognitionNotice = null
        recognitionError = null
        val result = runCatching {
            val bitmap = MathImageLoader.load(context, uri)
            try {
                withContext(Dispatchers.Default) {
                    recognitionService.recognize(bitmap)
                }
            } finally {
                bitmap.recycle()
            }
        }
        recognizing = false
        result.onSuccess { text ->
            if (text.isBlank()) {
                recognitionError = recognitionFailed
            } else {
                applyRecognizedText(text, R.string.math_recognition_success, fromSource = false)
            }
        }.onFailure {
            recognitionError = recognitionFailed
        }
    }

    suspend fun recognizeSource() {
        if (recognizing) return
        recognizing = true
        recognitionNotice = null
        recognitionError = null
        val result = runCatching {
            withContext(Dispatchers.Default) {
                val bitmap = FormulaCandidateRasterizer.renderSourceStrokes(sourceStrokes)
                    ?: error("No source ink")
                try {
                    recognitionService.recognize(bitmap)
                } finally {
                    bitmap.recycle()
                }
            }
        }
        recognizing = false
        result.onSuccess { text ->
            if (text.isBlank()) {
                recognitionError = reRecognizeFailed
            } else {
                applyRecognizedText(text, R.string.math_re_recognize_success, fromSource = true)
            }
        }.onFailure {
            recognitionError = reRecognizeFailed
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { recognizeImage(uri) }
        }
    }

    fun openPicker() {
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun startModelDownload() {
        if (downloadProgress != null) return
        downloadError = false
        downloadProgress = 0f
        scope.launch {
            val result = runCatching {
                var lastPercent = -1
                recognitionService.downloadModel { downloaded, total ->
                    val percent = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                    if (percent != lastPercent) {
                        lastPercent = percent
                        scope.launch(Dispatchers.Main) {
                            downloadProgress = if (total > 0) {
                                downloaded.toFloat() / total
                            } else {
                                0f
                            }
                        }
                    }
                }
            }
            downloadProgress = null
            if (result.isSuccess) {
                showModelDialog = false
                when (modelAction) {
                    ModelAction.IMAGE -> openPicker()
                    ModelAction.RECOGNIZE_SOURCE -> scope.launch { recognizeSource() }
                }
            } else {
                downloadError = true
            }
        }
    }

    fun onFromImage() {
        if (recognizing || downloadProgress != null) return
        if (recognitionService.isModelInstalled()) {
            openPicker()
        } else {
            downloadError = false
            modelAction = ModelAction.IMAGE
            showModelDialog = true
        }
    }

    fun onReRecognize() {
        if (recognizing || downloadProgress != null || sourceStrokes.isEmpty()) return
        if (recognitionService.isModelInstalled()) {
            scope.launch { recognizeSource() }
        } else {
            downloadError = false
            modelAction = ModelAction.RECOGNIZE_SOURCE
            showModelDialog = true
        }
    }

    fun switchMode(newMode: MathEditorMode) {
        if (newMode == mode) return
        if (newMode == MathEditorMode.VISUAL) {
            val text = sourceValue.text
            val newCursor = sourceValue.selection.start.coerceIn(0, text.length)
            editorState.updateText(text)
            editorState.moveCursorTo(newCursor)
            latex = text
            cursor = newCursor
        } else {
            sourceValue = TextFieldValue(
                text = latex,
                selection = TextRange(cursor.coerceIn(0, latex.length))
            )
        }
        mode = newMode
    }

    fun insertPaletteItem(item: MathPaletteItem) {
        val start = editorState.cursorOffset
        editorState.insert(item.latex)
        editorState.moveCursorTo(
            (start + item.cursorOffset).coerceIn(0, editorState.text.length)
        )
    }

    fun insertRawText(text: String) {
        val start = editorState.cursorOffset
        editorState.insert(text)
        editorState.moveCursorTo(
            (start + text.length).coerceIn(0, editorState.text.length)
        )
    }

    fun submit() {
        if (latex.isBlank() || exporting) return
        exporting = true
        error = null
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                exporter.exportSvg(
                    latex,
                    exportConfig,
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
                val draft = MathBlockDraft(
                    latex = latex,
                    svg = result.svg,
                    svgWidth = result.width.toFloat(),
                    svgHeight = result.height.toFloat()
                )
                if (reRecognized && onConfirmReRecognized != null) {
                    onConfirmReRecognized(draft)
                } else {
                    onConfirm(draft)
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val split = mathEditorSplit(LocalConfiguration.current.orientation)
        val layoutIsLandscape = split == MathEditorSplit.SIDE_BY_SIDE
        val density = LocalDensity.current
        val keyboardVisible = WindowInsets.ime.getBottom(density) > 0
        val compactPreview = shouldCompactPreview(split, keyboardVisible)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            if (layoutIsLandscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    MathPreviewPane(
                        latex = latex,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("math-editor-preview")
                    )
                    MathEditorPanel(
                        mode = mode,
                        latex = latex,
                        editing = editing,
                        editorState = editorState,
                        sourceValue = sourceValue,
                        exporting = exporting,
                        error = error,
                        landscape = true,
                        recognizing = recognizing,
                        recognitionNotice = recognitionNotice,
                        recognitionError = recognitionError,
                        onSourceValueChange = { value ->
                            sourceValue = value
                            latex = value.text
                            cursor = value.selection.start
                        },
                        onModeChange = ::switchMode,
                        onFromImage = ::onFromImage,
                        onQuickInsert = ::insertRawText,
                        onPaletteInsert = ::insertPaletteItem,
                        onVisualStateChange = { text, newCursor ->
                            latex = text
                            cursor = newCursor
                        },
                        onShowSource = { switchMode(MathEditorMode.LATEX) },
                        onPlot = onPlot,
                        onDeleteWithSource = onDeleteWithSource,
                        onReRecognize = if (editing && sourceStrokes.isNotEmpty()) {
                            ::onReRecognize
                        } else {
                            null
                        },
                        kernelOperations = kernelOperations,
                        onKernelOperation = onKernelOperation,
                        isKernelResultStale = isKernelResultStale,
                        onRecomputeResult = onRecomputeResult,
                        onConfirm = ::submit,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .imePadding()
                            .testTag("math-editor-panel")
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (compactPreview) {
                        MathCompactPreview(
                            latex = latex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("math-editor-preview")
                        )
                    } else {
                        MathPreviewPane(
                            latex = latex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.9f)
                                .testTag("math-editor-preview")
                        )
                    }
                    MathEditorPanel(
                        mode = mode,
                        latex = latex,
                        editing = editing,
                        editorState = editorState,
                        sourceValue = sourceValue,
                        exporting = exporting,
                        error = error,
                        landscape = false,
                        recognizing = recognizing,
                        recognitionNotice = recognitionNotice,
                        recognitionError = recognitionError,
                        onSourceValueChange = { value ->
                            sourceValue = value
                            latex = value.text
                            cursor = value.selection.start
                        },
                        onModeChange = ::switchMode,
                        onFromImage = ::onFromImage,
                        onQuickInsert = ::insertRawText,
                        onPaletteInsert = ::insertPaletteItem,
                        onVisualStateChange = { text, newCursor ->
                            latex = text
                            cursor = newCursor
                        },
                        onShowSource = { switchMode(MathEditorMode.LATEX) },
                        onPlot = onPlot,
                        onDeleteWithSource = onDeleteWithSource,
                        onReRecognize = if (editing && sourceStrokes.isNotEmpty()) {
                            ::onReRecognize
                        } else {
                            null
                        },
                        kernelOperations = kernelOperations,
                        onKernelOperation = onKernelOperation,
                        isKernelResultStale = isKernelResultStale,
                        onRecomputeResult = onRecomputeResult,
                        onConfirm = ::submit,
                        onDelete = onDelete,
                        onDismiss = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (compactPreview) 1f else 1.1f)
                            .imePadding()
                            .testTag("math-editor-panel")
                    )
                }
            }
        }
    }

    if (showModelDialog) {
        MathRecognitionModelDialog(
            progress = downloadProgress,
            error = downloadError,
            onDownload = ::startModelDownload,
            onDismiss = {
                if (downloadProgress == null) showModelDialog = false
            }
        )
    }
}

@Composable
private fun MathEditorPanel(
    mode: MathEditorMode,
    latex: String,
    editing: Boolean,
    editorState: EditorState,
    sourceValue: TextFieldValue,
    exporting: Boolean,
    error: String?,
    landscape: Boolean,
    recognizing: Boolean,
    recognitionNotice: Int?,
    recognitionError: String?,
    onSourceValueChange: (TextFieldValue) -> Unit,
    onModeChange: (MathEditorMode) -> Unit,
    onFromImage: () -> Unit,
    onQuickInsert: (String) -> Unit,
    onPaletteInsert: (MathPaletteItem) -> Unit,
    onVisualStateChange: (String, Int) -> Unit,
    onShowSource: () -> Unit,
    onConfirm: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onPlot: (() -> Unit)? = null,
    onDeleteWithSource: (() -> Unit)? = null,
    onReRecognize: (() -> Unit)? = null,
    kernelOperations: List<KernelOperation> = emptyList(),
    onKernelOperation: ((KernelOperation) -> Unit)? = null,
    isKernelResultStale: Boolean = false,
    onRecomputeResult: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = if (landscape) {
        RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
    } else {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MathEditorHeader(
                mode = mode,
                onModeChange = onModeChange,
                onFromImage = onFromImage,
                imageEnabled = !recognizing
            )
            MathRecognitionStatus(
                recognizing = recognizing,
                noticeRes = recognitionNotice,
                error = recognitionError
            )

            if (isKernelResultStale) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.math_kernel_result_stale),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    if (onRecomputeResult != null) {
                        TextButton(
                            onClick = onRecomputeResult,
                            enabled = !exporting,
                            modifier = Modifier.testTag("math-recompute-result")
                        ) {
                            Text(stringResource(R.string.math_kernel_result_recompute))
                        }
                    }
                }
            }

            if (kernelOperations.isNotEmpty() && onKernelOperation != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    kernelOperations.forEach { operation ->
                        TextButton(
                            onClick = { onKernelOperation(operation) },
                            enabled = !exporting && !recognizing,
                            modifier = Modifier.testTag(
                                "math-kernel-${operation.name.lowercase()}"
                            )
                        ) {
                            Text(stringResource(operation.labelRes()))
                        }
                    }
                }
            }

            if (mode == MathEditorMode.VISUAL) {
                MathVisualEditor(
                    editorState = editorState,
                    config = remember {
                        LatexConfig(
                            fontSize = 20.sp,
                            theme = LatexTheme.light(),
                            accessibilityEnabled = true
                        )
                    },
                    maxCanvasHeight = if (landscape) 260.dp else 200.dp,
                    onStateChange = onVisualStateChange,
                    onShowSource = onShowSource
                )
                MathNumberRow(
                    onInsert = onQuickInsert,
                    modifier = Modifier.testTag("math-number-row")
                )
                MathQuickExpressionRow(
                    onInsert = onQuickInsert,
                    modifier = Modifier.testTag("math-quick-expression-row")
                )
                MathPalette(
                    onInsert = onPaletteInsert,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("math-palette")
                )
            } else {
                OutlinedTextField(
                    value = sourceValue,
                    onValueChange = onSourceValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    label = { Text(stringResource(R.string.math_latex_label)) },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp
                    ),
                    minLines = 6,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
                    ),
                    supportingText = {
                        Text(stringResource(R.string.math_editor_source_hint))
                    }
                )
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            MathEditorActions(
                editing = editing,
                exporting = exporting,
                recognizing = recognizing,
                latex = latex,
                onConfirm = onConfirm,
                onDelete = onDelete,
                onDismiss = onDismiss,
                onPlot = onPlot,
                onDeleteWithSource = onDeleteWithSource,
                onReRecognize = onReRecognize
            )
        }
    }
}

@Composable
private fun MathEditorHeader(
    mode: MathEditorMode,
    onModeChange: (MathEditorMode) -> Unit,
    onFromImage: () -> Unit,
    imageEnabled: Boolean
) {
    val imageDescription = stringResource(R.string.math_editor_image_description)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.math_block_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onFromImage,
            enabled = imageEnabled,
            modifier = Modifier
                .testTag("math-image")
                .semantics { contentDescription = imageDescription }
        ) {
            Text(stringResource(R.string.math_editor_image))
        }
        FilterChip(
            selected = mode == MathEditorMode.VISUAL,
            onClick = { onModeChange(MathEditorMode.VISUAL) },
            label = { Text(stringResource(R.string.math_editor_visual)) },
            modifier = Modifier.testTag("math-mode-visual")
        )
        FilterChip(
            selected = mode == MathEditorMode.LATEX,
            onClick = { onModeChange(MathEditorMode.LATEX) },
            label = { Text(stringResource(R.string.math_editor_latex)) },
            modifier = Modifier.testTag("math-mode-latex")
        )
    }
}

@Composable
private fun MathEditorActions(
    editing: Boolean,
    exporting: Boolean,
    recognizing: Boolean,
    latex: String,
    onConfirm: () -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onPlot: (() -> Unit)? = null,
    onDeleteWithSource: (() -> Unit)? = null,
    onReRecognize: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    enabled = !exporting
                ) {
                    Text(
                        stringResource(
                            if (onDeleteWithSource != null) {
                                R.string.math_reveal_source
                            } else {
                                R.string.math_delete
                            }
                        )
                    )
                }
            }
            if (onReRecognize != null) {
                TextButton(
                    onClick = onReRecognize,
                    enabled = !exporting && !recognizing,
                    modifier = Modifier.testTag("math-re-recognize")
                ) {
                    Text(stringResource(R.string.math_re_recognize))
                }
            }
            if (onDeleteWithSource != null) {
                TextButton(
                    onClick = onDeleteWithSource,
                    enabled = !exporting,
                    modifier = Modifier.testTag("math-delete-with-source")
                ) {
                    Text(stringResource(R.string.math_delete_with_source))
                }
            }
            if (onPlot != null) {
                TextButton(
                    onClick = onPlot,
                    enabled = !exporting,
                    modifier = Modifier.testTag("math-plot")
                ) {
                    Text(stringResource(R.string.math_plot_action))
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        TextButton(
            onClick = onDismiss,
            enabled = !exporting
        ) {
            Text(stringResource(R.string.cancel))
        }
        Button(
            onClick = onConfirm,
            enabled = latex.isNotBlank() && !exporting,
            modifier = Modifier.testTag("math-confirm")
        ) {
            if (exporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(
                    stringResource(
                        if (editing) R.string.math_update else R.string.math_insert
                    )
                )
            }
        }
    }
}

private enum class ModelAction { IMAGE, RECOGNIZE_SOURCE }

private fun KernelOperation.labelRes(): Int = when (this) {
    KernelOperation.SIMPLIFY -> R.string.kernel_op_simplify
    KernelOperation.EXPAND -> R.string.kernel_op_expand
    KernelOperation.FACTOR -> R.string.kernel_op_factor
    KernelOperation.SOLVE -> R.string.kernel_op_solve
    KernelOperation.DIFFERENTIATE -> R.string.kernel_op_differentiate
    KernelOperation.INTEGRATE -> R.string.kernel_op_integrate
    KernelOperation.EVALUATE -> R.string.kernel_op_evaluate
    KernelOperation.PLOT_2D -> R.string.kernel_op_plot_2d
    KernelOperation.PLOT_3D -> R.string.kernel_op_plot_3d
}
