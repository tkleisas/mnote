@file:Suppress("CyclomaticComplexMethod", "LongMethod", "LongParameterList")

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
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.editor.chrome.ImmersiveSystemBars
import dev.mnote.app.ui.editor.formula.FormulaGhostActions
import dev.mnote.app.ui.editor.geometry.GeometryActions
import dev.mnote.app.ui.editor.geometry.GeometryLabelDialog
import dev.mnote.app.ui.editor.ink.InkCallbacks
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.app.ui.editor.ink.PageSurfaceOptions
import dev.mnote.app.ui.editor.math.MathBlockActions
import dev.mnote.app.ui.editor.math.MathBlockDialog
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

@Suppress("LongMethod")
@Composable
internal fun EditorBody(
    state: EditorUiState,
    viewModel: EditorViewModel,
    contentPadding: PaddingValues,
    onPageAreaFractionChanged: (Float) -> Unit,
    pageActions: PageContentActions,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val page = state.page
        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            page == null -> EditorLoadFailure(
                onRetry = viewModel::load,
                modifier = Modifier.align(Alignment.Center)
            )

            else -> PageInkSurface(
                page = page,
                toolConfig = state.toolConfig,
                callbacks = InkCallbacks(
                    onStrokesFinished = viewModel::saveStrokes,
                    onErase = viewModel::eraseStrokes,
                    onEraseShapes = viewModel::eraseGeometryShapes,
                    onMoveStrokes = viewModel::moveStrokes,
                    onRotateStrokes = viewModel::rotateStrokes,
                    onTransformSelection = viewModel::transformSelection,
                    onScaleSelection = viewModel::scaleSelection,
                    onDuplicateSelection = viewModel::duplicateSelection,
                    onSetLocked = viewModel::setSelectionLocked,
                    onHideSelection = viewModel::hideSelection,
                    onSetOpacity = viewModel::setSelectionOpacity,
                    onShowHidden = viewModel::showHiddenObjects,
                    onDeleteSelection = viewModel::deleteSelection,
                    onGroupSelection = viewModel::groupSelection,
                    onUngroupSelection = viewModel::ungroupSelection,
                    onDuplicateStrokes = viewModel::duplicateStrokes,
                    onRecognizeStroke = viewModel::recognizeStroke,
                    onRecognizeFormula = viewModel::recognizeFormulaSelection,
                    onDeleteMath = viewModel::deleteMathBlocks,
                    onLiveInk = viewModel.presentation::sendLiveInk,
                    onLaser = viewModel.presentation::sendLaser
                ),
                options = PageSurfaceOptions(
                    contentPadding = contentPadding,
                    liveInkEnabled = state.presentation is PresentationUiState.Running,
                    laserActive = state.laserActive,
                    inkHistoryRevision = state.inkHistoryRevision,
                    pageView = state.pageView,
                    onPageViewChange = viewModel::setPageView,
                    mathActions = pageActions.math,
                    geometryActions = pageActions.geometry,
                    imageActions = pageActions.image,
                    plotActions = pageActions.plot,
                    snapEnabled = state.snapEnabled,
                    fillShapes = state.fillShapes,
                    showMeasurements = state.showMeasurements,
                    showGuides = state.showGuides,
                    onPageAreaFractionChanged = onPageAreaFractionChanged,
                    formulaGhost = state.formulaAssist.ghost,
                    formulaGhostActions = FormulaGhostActions(
                        onApprove = viewModel::approveFormulaGhost,
                        onDismiss = viewModel::dismissFormulaGhost,
                        onResize = viewModel::resizeFormulaGhost,
                        onEdit = viewModel::editFormulaGhost
                    )
                ),
                modifier = Modifier.fillMaxSize()
            )
        }

        val errorRes = when (state.error) {
            EditorError.SAVE_FAILED -> R.string.error_save
            EditorError.PAGE_FAILED -> R.string.error_page
            EditorError.ERASE_FAILED -> R.string.error_erase
            EditorError.NOTES_FAILED -> R.string.error_notes
            EditorError.HISTORY_FAILED -> R.string.error_history
            EditorError.RECOGNITION_FAILED -> R.string.error_recognition
            EditorError.KERNEL_UNAVAILABLE -> R.string.error_kernel_unavailable
            EditorError.KERNEL_FAILED -> R.string.error_kernel_failed
            else -> null
        }
        if (page != null && errorRes != null) {
            Text(
                text = stringResource(errorRes),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun EditorLoadFailure(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.error_editor_load),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.retry))
        }
    }
}
