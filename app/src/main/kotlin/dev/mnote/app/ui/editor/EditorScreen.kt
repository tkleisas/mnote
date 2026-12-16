@file:Suppress("LongMethod", "LongParameterList")

package dev.mnote.app.ui.editor

import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mnote.app.R
import dev.mnote.app.export.NotebookPdfExporter
import dev.mnote.app.export.PagePngExporter
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.plot.LatexPlotNormalizer
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.recognition.RecognitionSampleRecorder
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.editor.chrome.ImmersiveSystemBars
import dev.mnote.app.ui.editor.formula.FormulaAssistHost
import dev.mnote.app.ui.editor.geometry.GeometryActions
import dev.mnote.app.ui.editor.geometry.GeometryLabelDialog
import dev.mnote.app.ui.editor.image.ImageBlockActions
import dev.mnote.app.ui.editor.ink.InkCallbacks
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.app.ui.editor.ink.PageSurfaceOptions
import dev.mnote.app.ui.editor.kernel.KernelResultHost
import dev.mnote.app.ui.editor.math.MathBlockActions
import dev.mnote.app.ui.editor.math.MathBlockDialog
import dev.mnote.app.ui.editor.plot.KernelPlotDialog
import dev.mnote.app.ui.editor.plot.PlotBlockActions
import dev.mnote.app.ui.editor.plot.PlotDialog
import dev.mnote.app.ui.editor.plot.PlotStyleDialog
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary
import dev.mnote.core.model.ShapePoint
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    notebookId: NotebookId,
    repository: NotebookRepository,
    pdfExporter: NotebookPdfExporter,
    pngExporter: PagePngExporter,
    settingsRepository: SettingsRepository,
    mathRecognitionService: MathRecognitionService,
    recognitionSampleRecorder: RecognitionSampleRecorder,
    kernelService: KernelService,
    onBack: () -> Unit
) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor-${notebookId.value}",
        factory = EditorViewModel.factory(
            notebookId = notebookId,
            repository = repository,
            pdfExporter = pdfExporter,
            pngExporter = pngExporter,
            mathRecognitionService = mathRecognitionService,
            sampleRecorder = recognitionSampleRecorder,
            settingsRepository = settingsRepository,
            kernelService = kernelService
        )
    )
    EditorScreenContent(
        viewModel = viewModel,
        settingsRepository = settingsRepository,
        mathRecognitionService = mathRecognitionService,
        onBack = onBack
    )
}

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
private fun EditorScreenContent(
    viewModel: EditorViewModel,
    settingsRepository: SettingsRepository,
    mathRecognitionService: MathRecognitionService,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preferences by settingsRepository.chromePreferences.collectAsStateWithLifecycle(
        initialValue = ChromePreferences()
    )
    val mathEditorMode by settingsRepository.mathEditorMode.collectAsStateWithLifecycle(
        initialValue = MathEditorMode.VISUAL
    )
    val kernelSettings by settingsRepository.kernelSettings.collectAsStateWithLifecycle(
        initialValue = KernelSettings()
    )
    var showPages by rememberSaveable { mutableStateOf(false) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    var showMath by rememberSaveable { mutableStateOf(false) }
    var showPlot by rememberSaveable { mutableStateOf(false) }
    var plotInitialExpression by rememberSaveable { mutableStateOf<String?>(null) }
    var plotSourceMathId by rememberSaveable { mutableStateOf<String?>(null) }
    var plotSourceRevision by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPlotId by rememberSaveable { mutableStateOf<String?>(null) }
    var kernelPlotSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var kernelPlotOperation by rememberSaveable {
        mutableStateOf(KernelOperation.PLOT_2D.name)
    }
    var editingMathId by rememberSaveable { mutableStateOf<String?>(null) }
    val editingMath = editingMathId?.let { id ->
        state.page?.mathBlocks?.firstOrNull { it.id.value == id }
    }
    var showPresentation by rememberSaveable { mutableStateOf(false) }
    var focusMode by rememberSaveable { mutableStateOf(false) }
    var labelPoint by remember { mutableStateOf<ShapePoint?>(null) }
    var editingLabel by remember { mutableStateOf<GeometryShape?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberPdfExportLauncher(viewModel::exportPdf)
    val pngLauncher = rememberPngExportLauncher(viewModel::exportPng)
    PdfExportSnackbarEffect(
        status = state.exportStatus,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::consumeExportStatus
    )
    PngExportSnackbarEffect(
        status = state.pngExportStatus,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::consumePngExportStatus
    )

    val stopAndBack = {
        viewModel.presentation.stop()
        onBack()
    }
    BackHandler {
        if (focusMode) focusMode = false else stopAndBack()
    }

    EditorContent(
        state = state,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
        chrome = EditorChrome(
            preferences = preferences,
            focusMode = focusMode,
            actions = EditorActions(
                onBack = stopAndBack,
                onPages = { showPages = true },
                onNotes = { showNotes = true },
                onMath = {
                    editingMathId = null
                    showMath = true
                },
                onPlot = {
                    plotInitialExpression = null
                    plotSourceMathId = null
                    plotSourceRevision = null
                    showPlot = true
                },
                onPresent = { showPresentation = true },
                onExport = { exportLauncher.launch(suggestedPdfName(state.notebookTitle)) },
                onExportPng = { pngLauncher.launch(suggestedPngName(state.notebookTitle)) },
                onSelectPage = viewModel::selectPage,
                onAddPage = viewModel::addPage
            ),
            callbacks = chromeCallbacks(scope, settingsRepository) { focusMode = it }
        ),
        imageActions = ImageBlockActions(
            onMove = viewModel::moveImageBlock,
            onResize = viewModel::resizeImageBlock,
            onRotate = viewModel::rotateImageBlock,
            onDelete = viewModel::deleteImageBlock
        ),
        plotActions = PlotBlockActions(
            onMove = viewModel::movePlotBlock,
            onResize = viewModel::resizePlotBlock,
            onRotate = viewModel::rotatePlotBlock,
            onDelete = viewModel::deletePlotBlock,
            onEditStyle = { editingPlotId = it.id.value },
            onDuplicate = viewModel::duplicatePlotBlock
        ),
        mathActions = MathBlockActions(
            onEdit = {
                editingMathId = it.id.value
                showMath = true
            },
            onMove = viewModel::moveMathBlock,
            onResize = viewModel::resizeMathBlock,
            onRotate = viewModel::rotateMathBlock,
            onDelete = viewModel::deleteMathBlock
        ),
        geometryActions = GeometryActions(
            onInsert = viewModel::insertGeometryShape,
            onUpdate = viewModel::updateGeometryShape,
            onDelete = viewModel::deleteGeometryShape,
            onDuplicate = viewModel::duplicateGeometryShape,
            onLabel = { labelPoint = it },
            onEditLabel = { editingLabel = it }
        )
    )

    FormulaAssistHost(
        viewModel = viewModel,
        page = state.page,
        enabled = state.formulaAssist.enabled,
        recognitionService = mathRecognitionService
    )

    EditorDialogs(
        showPages = showPages,
        showPresentation = showPresentation,
        state = state,
        viewModel = viewModel,
        onDismissPages = { showPages = false },
        onDismissPresentation = { showPresentation = false }
    )

    PageNotesHost(
        show = showNotes,
        state = state,
        onSave = viewModel::saveNotes,
        onDismiss = { showNotes = false }
    )

    FormulaGhostEditHost(
        state = state,
        initialMode = mathEditorMode,
        recognitionService = mathRecognitionService,
        viewModel = viewModel
    )

    KernelResultHost(state = state, viewModel = viewModel)

    MathBlockHost(
        show = showMath,
        page = state.page,
        editing = editingMath,
        initialMode = mathEditorMode,
        recognitionService = mathRecognitionService,
        viewModel = viewModel,
        onDismiss = {
            showMath = false
            editingMathId = null
        },
        onPlot = { block ->
            plotInitialExpression = runCatching {
                LatexPlotNormalizer.normalize(block.latex)
            }.getOrElse { block.latex }
            plotSourceMathId = block.id.value
            plotSourceRevision = block.latex
            showMath = false
            editingMathId = null
            showPlot = true
        },
        kernelEnabled = kernelSettings.active,
        onKernelOperation = { block, operation ->
            if (
                operation == KernelOperation.PLOT_2D ||
                operation == KernelOperation.PLOT_3D
            ) {
                kernelPlotSourceId = block.id.value
                kernelPlotOperation = operation.name
            } else {
                viewModel.requestKernelOperation(block, operation)
            }
        },
        onRecomputeResult = viewModel::recomputeKernelResult
    )

    val kernelPlotSource = kernelPlotSourceId?.let { id ->
        state.page?.mathBlocks?.firstOrNull { it.id.value == id }
    }
    if (kernelPlotSource != null) {
        val operation = runCatching { KernelOperation.valueOf(kernelPlotOperation) }
            .getOrDefault(KernelOperation.PLOT_2D)
        KernelPlotDialog(
            sourceLatex = kernelPlotSource.latex,
            initialOperation = operation,
            onConfirm = { range ->
                viewModel.requestKernelPlot(kernelPlotSource, operation, range)
                kernelPlotSourceId = null
            },
            onDismiss = { kernelPlotSourceId = null }
        )
    }

    val editingPlot = editingPlotId?.let { id ->
        state.page?.plots?.firstOrNull { it.id.value == id }
    }
    if (editingPlot != null) {
        PlotStyleDialog(
            plot = editingPlot,
            onConfirm = {
                viewModel.updatePlot(it)
                editingPlotId = null
            },
            onDismiss = { editingPlotId = null },
            onBringToFront = { viewModel.reorderPlot(editingPlot.id, toFront = true) },
            onSendToBack = { viewModel.reorderPlot(editingPlot.id, toFront = false) },
            sourceMath = state.page?.mathBlocks?.firstOrNull {
                it.id == editingPlot.sourceMathId
            }
        )
    }

    if (showPlot) {
        state.page?.let { page ->
            PlotDialog(
                page = page,
                onConfirm = {
                    viewModel.insertPlot(it)
                    showPlot = false
                    plotInitialExpression = null
                    plotSourceMathId = null
                    plotSourceRevision = null
                },
                onDismiss = {
                    showPlot = false
                    plotInitialExpression = null
                    plotSourceMathId = null
                    plotSourceRevision = null
                },
                initialExpression = plotInitialExpression,
                sourceMathId = plotSourceMathId?.let { dev.mnote.core.model.ItemId(it) },
                sourceRevision = plotSourceRevision
            )
        }
    }

    val pendingLabel = labelPoint
    val labelToEdit = editingLabel
    if (pendingLabel != null || labelToEdit != null) {
        GeometryLabelDialog(
            initialText = labelToEdit?.text.orEmpty(),
            editing = labelToEdit != null,
            onConfirm = { text ->
                if (labelToEdit != null) {
                    viewModel.updateGeometryShape(labelToEdit.copy(text = text))
                } else if (pendingLabel != null) {
                    viewModel.insertGeometryLabel(pendingLabel, text)
                }
                labelPoint = null
                editingLabel = null
            },
            onDelete = labelToEdit?.let { label ->
                {
                    viewModel.deleteGeometryShape(label)
                    labelPoint = null
                    editingLabel = null
                }
            },
            onDismiss = {
                labelPoint = null
                editingLabel = null
            }
        )
    }
}

internal data class EditorActions(
    val onBack: () -> Unit,
    val onPages: () -> Unit,
    val onNotes: () -> Unit,
    val onMath: () -> Unit,
    val onPlot: () -> Unit,
    val onPresent: () -> Unit,
    val onExport: () -> Unit,
    val onExportPng: () -> Unit,
    val onSelectPage: (PageId) -> Unit,
    val onAddPage: () -> Unit
)

private fun chromeCallbacks(
    scope: CoroutineScope,
    settingsRepository: SettingsRepository,
    onFocusModeChange: (Boolean) -> Unit
): ChromeCallbacks = ChromeCallbacks(
    onFocusModeChange = onFocusModeChange,
    onPaletteEdgePlacement = { side, verticalFraction ->
        scope.launch {
            settingsRepository.setPaletteSide(side)
            settingsRepository.setEdgePaletteY(verticalFraction)
        }
    },
    onPaletteFreePlacement = { horizontalFraction, verticalFraction ->
        scope.launch {
            settingsRepository.setFreePalettePosition(horizontalFraction, verticalFraction)
        }
    }
)

internal data class ChromeCallbacks(
    val onFocusModeChange: (Boolean) -> Unit,
    val onPaletteEdgePlacement: (PaletteSide, Float) -> Unit,
    val onPaletteFreePlacement: (Float, Float) -> Unit
)

internal data class EditorChrome(
    val preferences: ChromePreferences,
    val focusMode: Boolean,
    val actions: EditorActions,
    val callbacks: ChromeCallbacks
)
