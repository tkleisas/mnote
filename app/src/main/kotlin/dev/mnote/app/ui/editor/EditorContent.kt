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
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.ChromePreferences
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.editor.chrome.ImmersiveSystemBars
import dev.mnote.app.ui.editor.geometry.GeometryActions
import dev.mnote.app.ui.editor.geometry.GeometryLabelDialog
import dev.mnote.app.ui.editor.image.ImageBlockActions
import dev.mnote.app.ui.editor.ink.InkCallbacks
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.app.ui.editor.ink.PageSurfaceOptions
import dev.mnote.app.ui.editor.math.MathBlockActions
import dev.mnote.app.ui.editor.math.MathBlockDialog
import dev.mnote.app.ui.editor.plot.PlotBlockActions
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
internal fun EditorContent(
    state: EditorUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: EditorViewModel,
    chrome: EditorChrome,
    mathActions: MathBlockActions,
    geometryActions: GeometryActions,
    imageActions: ImageBlockActions,
    plotActions: PlotBlockActions
) {
    var pageAreaPercent by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val debuggable = remember(context) {
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    val reservedRail = if (chrome.preferences.paletteMode == PaletteMode.DOCKED &&
        !chrome.focusMode
    ) {
        60.dp
    } else {
        0.dp
    }
    val contentPadding = when {
        reservedRail == 0.dp -> PaddingValues(0.dp)
        chrome.preferences.paletteSide == PaletteSide.LEFT -> PaddingValues(start = reservedRail)
        else -> PaddingValues(end = reservedRail)
    }
    val pageModifier = pageModifier(chrome.preferences.hideSystemBars)

    ImmersiveSystemBars(enabled = chrome.preferences.hideSystemBars)
    KeepScreenOn(enabled = state.presentation is PresentationUiState.Running)

    Box(modifier = Modifier.fillMaxSize()) {
        EditorBody(
            state = state,
            viewModel = viewModel,
            contentPadding = contentPadding,
            onPageAreaFractionChanged = { fraction ->
                pageAreaPercent = (fraction * 100f).roundToInt()
            },
            pageActions = PageContentActions(
                math = mathActions,
                geometry = geometryActions,
                image = imageActions,
                plot = plotActions
            ),
            modifier = pageModifier
        )
        EditorChromeOverlay(state = state, viewModel = viewModel, chrome = chrome)
        if (debuggable) {
            PageAreaBadge(
                percent = pageAreaPercent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .safeDrawingPadding()
                    .padding(12.dp)
            )
        }
        if (chrome.focusMode) {
            FocusRevealHandle(
                side = chrome.preferences.paletteSide,
                onClick = { chrome.callbacks.onFocusModeChange(false) }
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(16.dp)
        )
    }
}

private fun pageModifier(hideSystemBars: Boolean): Modifier = if (hideSystemBars) {
    Modifier.fillMaxSize()
} else {
    Modifier
        .fillMaxSize()
        .safeDrawingPadding()
}

@Composable
private fun EditorChromeOverlay(state: EditorUiState, viewModel: EditorViewModel, chrome: EditorChrome) {
    var paletteExpanded by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(12.dp)
    ) {
        if (chrome.focusMode) return@Box
        NotebookChip(
            title = state.notebookTitle,
            mode = chrome.preferences.notebookChipMode,
            actions = NotebookChipActions(
                onBack = chrome.actions.onBack,
                onPages = chrome.actions.onPages,
                onNotes = chrome.actions.onNotes,
                onMath = chrome.actions.onMath,
                onPlot = chrome.actions.onPlot,
                onPresent = chrome.actions.onPresent,
                onExport = chrome.actions.onExport,
                onExportPng = chrome.actions.onExportPng,
                onFocus = { chrome.callbacks.onFocusModeChange(true) }
            ),
            modifier = Modifier.align(Alignment.TopStart)
        )
        val presenting = state.presentation is PresentationUiState.Running
        val pageIndex = state.page?.let { page ->
            state.pages.indexOfFirst { it.id == page.id }
        } ?: -1
        if (!presenting && pageIndex >= 0) {
            PageNavigator(
                currentIndex = pageIndex,
                pageCount = state.pages.size,
                onPrevious = {
                    state.pages.getOrNull(pageIndex - 1)?.let { page ->
                        chrome.actions.onSelectPage(page.id)
                    }
                },
                onNext = {
                    state.pages.getOrNull(pageIndex + 1)?.let { page ->
                        chrome.actions.onSelectPage(page.id)
                    }
                },
                onAdd = chrome.actions.onAddPage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
            )
        }
        if (presenting) {
            PresenterOverlay(
                state = state,
                viewModel = viewModel,
                onFocus = { chrome.callbacks.onFocusModeChange(true) },
                onNotes = chrome.actions.onNotes
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (presenting) 68.dp else 0.dp)
        ) {
            ToolPaletteHost(
                state = state,
                preferences = chrome.preferences,
                expanded = paletteExpanded,
                actions = paletteActions(viewModel, chrome) { paletteExpanded = it }
            )
        }
    }
}

private fun paletteActions(
    viewModel: EditorViewModel,
    chrome: EditorChrome,
    onExpandedChange: (Boolean) -> Unit
): PaletteActions = PaletteActions(
    onExpandedChange = onExpandedChange,
    ink = InkActions(
        onToolSelected = viewModel::selectTool,
        onColorSelected = viewModel::selectColor,
        onSizeSelected = viewModel::selectSize
    ),
    geometry = GeometryPaletteActions(
        onSnapEnabledChange = viewModel::setSnapEnabled,
        onFillShapesChange = viewModel::setFillShapes,
        onMeasurementsChange = viewModel::setShowMeasurements,
        onGuidesChange = viewModel::setShowGuides
    ),
    formula = FormulaPaletteActions(
        onEnabledChange = viewModel::setFormulaAssistEnabled
    ),
    placement = PlacementActions(
        onEdgePlacement = chrome.callbacks.onPaletteEdgePlacement,
        onFreePlacement = chrome.callbacks.onPaletteFreePlacement
    ),
    history = HistoryActions(
        onUndo = viewModel::undo,
        onRedo = viewModel::redo
    ),
    zoom = ZoomActions(
        onZoomIn = viewModel::zoomIn,
        onZoomOut = viewModel::zoomOut,
        onFit = viewModel::fitPage
    )
)

@Composable
private fun PresenterOverlay(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onFocus: () -> Unit,
    onNotes: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        PresenterBar(
            state = state,
            viewModel = viewModel,
            onFocus = onFocus,
            onNotes = onNotes,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 1000.dp)
        )
        val currentIndex = state.pages.indexOfFirst { it.id == state.page?.id }
        val notes = state.page?.notes.orEmpty()
        SpeakerNotesCard(
            notes = notes,
            pageNumber = (currentIndex + 1).coerceAtLeast(0),
            onClick = onNotes,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 64.dp)
        )
        val nextPage = state.pages.getOrNull(currentIndex + 1)
        val preview = state.nextPagePreview
        if (currentIndex >= 0 && nextPage != null && preview != null) {
            NextPagePreviewCard(
                preview = preview,
                pageNumber = currentIndex + 2,
                onClick = { viewModel.selectPage(nextPage.id) },
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

internal data class PageContentActions(
    val math: MathBlockActions,
    val geometry: GeometryActions,
    val image: ImageBlockActions,
    val plot: PlotBlockActions
)

@Composable
private fun PageAreaBadge(percent: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        tonalElevation = 2.dp
    ) {
        Text(
            text = stringResource(R.string.debug_page_area, percent),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FocusRevealHandle(side: PaletteSide, onClick: () -> Unit) {
    val description = stringResource(R.string.focus_show_controls)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 4.dp),
        contentAlignment = if (side == PaletteSide.LEFT) {
            Alignment.CenterStart
        } else {
            Alignment.CenterEnd
        }
    ) {
        Surface(
            modifier = Modifier
                .width(32.dp)
                .height(112.dp)
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.95f),
            tonalElevation = 2.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (side == PaletteSide.LEFT) "›" else "‹")
            }
        }
    }
}
