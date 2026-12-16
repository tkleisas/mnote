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
import dev.mnote.app.kernel.isStaleKernelResult
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.editor.chrome.ImmersiveSystemBars
import dev.mnote.app.ui.editor.formula.formulaSourceStrokes
import dev.mnote.app.ui.editor.geometry.GeometryActions
import dev.mnote.app.ui.editor.geometry.GeometryLabelDialog
import dev.mnote.app.ui.editor.ink.InkCallbacks
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.app.ui.editor.ink.PageSurfaceOptions
import dev.mnote.app.ui.editor.math.MathBlockActions
import dev.mnote.app.ui.editor.math.MathBlockDialog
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

@Suppress("CyclomaticComplexMethod")
@Composable
internal fun MathBlockHost(
    show: Boolean,
    page: Page?,
    editing: MathBlock?,
    initialMode: MathEditorMode,
    recognitionService: MathRecognitionService,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit,
    onPlot: (MathBlock) -> Unit = {},
    kernelEnabled: Boolean = false,
    onKernelOperation: (MathBlock, KernelOperation) -> Unit = { _, _ -> },
    onRecomputeResult: (MathBlock) -> Unit = {}
) {
    if (!show || page == null) return
    val sourceStrokes = editing
        ?.takeIf { it.sourceIds.isNotEmpty() }
        ?.let { formulaSourceStrokes(page, it) }
        .orEmpty()
    MathBlockDialog(
        initialLatex = editing?.latex.orEmpty(),
        editing = editing != null,
        initialMode = initialMode,
        recognitionService = recognitionService,
        onConfirm = { draft ->
            if (editing == null) {
                viewModel.insertMathBlock(draft)
            } else {
                viewModel.updateMathBlock(editing, draft)
            }
            onDismiss()
        },
        onDelete = editing?.let { block ->
            {
                viewModel.deleteMathBlock(block)
                onDismiss()
            }
        },
        onDismiss = onDismiss,
        onPlot = editing?.let { block -> { onPlot(block) } },
        onDeleteWithSource = editing?.takeIf { it.sourceIds.isNotEmpty() }?.let { block ->
            {
                viewModel.deleteFormulaWithSource(block)
                onDismiss()
            }
        },
        sourceStrokes = sourceStrokes,
        onConfirmReRecognized = editing?.takeIf { sourceStrokes.isNotEmpty() }?.let { block ->
            { draft ->
                viewModel.updateReRecognizedMathBlock(block, draft)
                onDismiss()
            }
        },
        kernelOperations = if (editing != null && kernelEnabled) {
            KERNEL_DIALOG_OPERATIONS
        } else {
            emptyList()
        },
        onKernelOperation = editing
            ?.takeIf { kernelEnabled }
            ?.let { block ->
                { operation ->
                    onKernelOperation(block, operation)
                    onDismiss()
                }
            },
        isKernelResultStale = editing
            ?.let { block -> block.sourceMathId != null && block.isStaleKernelResult(page) } == true,
        onRecomputeResult = editing
            ?.takeIf { block -> block.sourceMathId != null && block.isStaleKernelResult(page) }
            ?.let { block ->
                {
                    onRecomputeResult(block)
                    onDismiss()
                }
            }
    )
}

@Composable
internal fun FormulaGhostEditHost(
    state: EditorUiState,
    initialMode: MathEditorMode,
    recognitionService: MathRecognitionService,
    viewModel: EditorViewModel
) {
    val ghost = state.formulaAssist.ghost
    if (!state.formulaAssist.editingGhost || ghost == null) return
    MathBlockDialog(
        initialLatex = ghost.latex,
        editing = true,
        initialMode = initialMode,
        recognitionService = recognitionService,
        onConfirm = { draft -> viewModel.approveFormulaGhost(draft) },
        onDelete = null,
        onDismiss = viewModel::cancelFormulaGhostEdit
    )
}

@Composable
internal fun PageNotesHost(show: Boolean, state: EditorUiState, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    if (!show) return
    val page = state.page ?: return
    val pageNumber = state.pages.indexOfFirst { it.id == page.id } + 1
    PageNotesDialog(
        notes = page.notes,
        pageNumber = pageNumber,
        onSave = { notes ->
            onSave(notes)
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

@Composable
internal fun EditorDialogs(
    showPages: Boolean,
    showPresentation: Boolean,
    state: EditorUiState,
    viewModel: EditorViewModel,
    onDismissPages: () -> Unit,
    onDismissPresentation: () -> Unit
) {
    if (showPages) {
        LaunchedEffect(showPages, state.pages.size) {
            viewModel.loadPageThumbnails()
        }
        PageManagerDialog(
            pages = state.pages,
            currentPageId = state.page?.id,
            thumbnails = state.pageThumbnails,
            actions = PageManagerActions(
                onSelect = { pageId ->
                    viewModel.selectPage(pageId)
                    onDismissPages()
                },
                onMove = viewModel::movePage,
                onAdd = viewModel::addPage,
                onDuplicate = viewModel::duplicatePage,
                onDelete = viewModel::deletePage,
                onDismiss = onDismissPages
            )
        )
    }
    if (showPresentation) {
        PresentationDialog(
            state = state.presentation,
            onStart = viewModel.presentation::start,
            onStop = viewModel.presentation::stop,
            onRefreshAddress = viewModel.presentation::refreshAddress,
            onDismiss = onDismissPresentation
        )
    }
    if (state.presentationAccessPending) {
        PresentationAccessDialog(
            onAllow = { viewModel.presentation.respondToAccess(true) },
            onDeny = { viewModel.presentation.respondToAccess(false) }
        )
    }
}

private val KERNEL_DIALOG_OPERATIONS = listOf(
    KernelOperation.SIMPLIFY,
    KernelOperation.EXPAND,
    KernelOperation.FACTOR,
    KernelOperation.SOLVE,
    KernelOperation.DIFFERENTIATE,
    KernelOperation.INTEGRATE,
    KernelOperation.EVALUATE,
    KernelOperation.PLOT_2D,
    KernelOperation.PLOT_3D
)
