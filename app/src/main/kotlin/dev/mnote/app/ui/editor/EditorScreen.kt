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

@Composable
fun EditorScreen(
    notebookId: NotebookId,
    repository: NotebookRepository,
    pdfExporter: NotebookPdfExporter,
    pngExporter: PagePngExporter,
    settingsRepository: SettingsRepository,
    mathRecognitionService: MathRecognitionService,
    onBack: () -> Unit
) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor-${notebookId.value}",
        factory = EditorViewModel.factory(
            notebookId = notebookId,
            repository = repository,
            pdfExporter = pdfExporter,
            pngExporter = pngExporter
        )
    )
    EditorScreenContent(
        viewModel = viewModel,
        settingsRepository = settingsRepository,
        mathRecognitionService = mathRecognitionService,
        onBack = onBack
    )
}

@Suppress("LongMethod")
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
    var showPages by rememberSaveable { mutableStateOf(false) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    var showMath by rememberSaveable { mutableStateOf(false) }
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
                onPresent = { showPresentation = true },
                onExport = { exportLauncher.launch(suggestedPdfName(state.notebookTitle)) },
                onExportPng = { pngLauncher.launch(suggestedPngName(state.notebookTitle)) },
                onSelectPage = viewModel::selectPage,
                onAddPage = viewModel::addPage
            ),
            callbacks = chromeCallbacks(scope, settingsRepository) { focusMode = it }
        ),
        mathActions = MathBlockActions(
            onEdit = {
                editingMathId = it.id.value
                showMath = true
            },
            onMove = viewModel::moveMathBlock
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
        }
    )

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

private data class EditorActions(
    val onBack: () -> Unit,
    val onPages: () -> Unit,
    val onNotes: () -> Unit,
    val onMath: () -> Unit,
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

private data class ChromeCallbacks(
    val onFocusModeChange: (Boolean) -> Unit,
    val onPaletteEdgePlacement: (PaletteSide, Float) -> Unit,
    val onPaletteFreePlacement: (Float, Float) -> Unit
)

private data class EditorChrome(
    val preferences: ChromePreferences,
    val focusMode: Boolean,
    val actions: EditorActions,
    val callbacks: ChromeCallbacks
)

@Suppress("LongMethod")
@Composable
private fun EditorContent(
    state: EditorUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: EditorViewModel,
    chrome: EditorChrome,
    mathActions: MathBlockActions,
    geometryActions: GeometryActions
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
                geometry = geometryActions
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

@Composable
private fun MathBlockHost(
    show: Boolean,
    page: Page?,
    editing: MathBlock?,
    initialMode: MathEditorMode,
    recognitionService: MathRecognitionService,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    if (!show || page == null) return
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
        onDismiss = onDismiss
    )
}

@Composable
private fun PageNotesHost(show: Boolean, state: EditorUiState, onSave: (String) -> Unit, onDismiss: () -> Unit) {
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
private fun EditorDialogs(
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

private data class PageContentActions(val math: MathBlockActions, val geometry: GeometryActions)

@Suppress("LongMethod")
@Composable
private fun EditorBody(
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
                    onDuplicateStrokes = viewModel::duplicateStrokes,
                    onRecognizeStroke = viewModel::recognizeStroke,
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
                    snapEnabled = state.snapEnabled,
                    fillShapes = state.fillShapes,
                    showMeasurements = state.showMeasurements,
                    showGuides = state.showGuides,
                    onPageAreaFractionChanged = onPageAreaFractionChanged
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
