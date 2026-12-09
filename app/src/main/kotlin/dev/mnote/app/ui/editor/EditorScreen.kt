package dev.mnote.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mnote.app.R
import dev.mnote.app.export.NotebookPdfExporter
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary

@Composable
fun EditorScreen(
    notebookId: NotebookId,
    repository: NotebookRepository,
    pdfExporter: NotebookPdfExporter,
    onBack: () -> Unit
) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor-${notebookId.value}",
        factory = EditorViewModel.factory(notebookId, repository, pdfExporter)
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPages by rememberSaveable { mutableStateOf(false) }
    var showPresentation by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val exportLauncher = rememberPdfExportLauncher(viewModel::exportPdf)
    PdfExportSnackbarEffect(
        status = state.exportStatus,
        snackbarHostState = snackbarHostState,
        onConsumed = viewModel::consumeExportStatus
    )

    val stopAndBack = {
        viewModel.stopPresentation()
        onBack()
    }
    BackHandler(onBack = stopAndBack)

    EditorContent(
        state = state,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
        chrome = EditorChrome(
            onBack = stopAndBack,
            onPages = { showPages = true },
            onPresent = { showPresentation = true },
            onExport = { exportLauncher.launch(suggestedPdfName(state.notebookTitle)) }
        )
    )

    PageManagerHost(
        show = showPages,
        pages = state.pages,
        currentPageId = state.page?.id,
        viewModel = viewModel,
        onDismiss = { showPages = false }
    )

    PresentationHost(
        show = showPresentation,
        state = state.presentation,
        viewModel = viewModel,
        onDismiss = { showPresentation = false }
    )
}

private data class EditorChrome(
    val onBack: () -> Unit,
    val onPages: () -> Unit,
    val onPresent: () -> Unit,
    val onExport: () -> Unit
)

@Composable
private fun EditorContent(
    state: EditorUiState,
    snackbarHostState: SnackbarHostState,
    viewModel: EditorViewModel,
    chrome: EditorChrome
) {
    // Keep the editor chrome height constant. Resizing the Ink authoring
    // surface (for example, with a save progress bar in the top bar) cancels
    // in-progress strokes and can silently lose subsequent input.
    Scaffold(
        topBar = {
            EditorTopBar(
                title = state.notebookTitle,
                onBack = chrome.onBack,
                onPages = chrome.onPages,
                onPresent = chrome.onPresent,
                onExport = chrome.onExport
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            EditorToolbar(
                toolConfig = state.toolConfig,
                onToolSelected = viewModel::selectTool,
                onColorSelected = viewModel::selectColor,
                onSizeSelected = viewModel::selectSize
            )
        }
    ) { padding ->
        EditorBody(
            state = state,
            onRetry = viewModel::load,
            onStrokesFinished = viewModel::saveStrokes,
            onErase = viewModel::eraseStrokes,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@Composable
private fun PageManagerHost(
    show: Boolean,
    pages: List<PageSummary>,
    currentPageId: PageId?,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    if (!show) return
    PageManagerDialog(
        pages = pages,
        currentPageId = currentPageId,
        onSelect = { pageId ->
            viewModel.selectPage(pageId)
            onDismiss()
        },
        onMove = viewModel::movePage,
        onAdd = viewModel::addPage,
        onDismiss = onDismiss
    )
}

@Composable
private fun PresentationHost(
    show: Boolean,
    state: PresentationUiState,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit
) {
    if (!show) return
    PresentationDialog(
        state = state,
        onStart = viewModel::startPresentation,
        onStop = viewModel::stopPresentation,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTopBar(
    title: String,
    onBack: () -> Unit,
    onPages: () -> Unit,
    onPresent: () -> Unit,
    onExport: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = title.ifBlank { stringResource(R.string.app_name) }
            )
        },
        navigationIcon = {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back))
            }
        },
        actions = {
            TextButton(onClick = onPresent) {
                Text(stringResource(R.string.present))
            }
            TextButton(onClick = onPages) {
                Text(stringResource(R.string.pages_title))
            }
            TextButton(onClick = onExport) {
                Text(stringResource(R.string.export_pdf))
            }
        }
    )
}

@Composable
private fun EditorBody(
    state: EditorUiState,
    onRetry: () -> Unit,
    onStrokesFinished: (List<NewInkStroke>) -> Unit,
    onErase: (List<ByteArray>) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val page = state.page
        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            page == null -> EditorLoadFailure(
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center)
            )

            else -> PageInkSurface(
                page = page,
                toolConfig = state.toolConfig,
                onStrokesFinished = onStrokesFinished,
                onErase = onErase,
                modifier = Modifier.fillMaxSize()
            )
        }

        val errorRes = when (state.error) {
            EditorError.SAVE_FAILED -> R.string.error_save
            EditorError.PAGE_FAILED -> R.string.error_page
            EditorError.ERASE_FAILED -> R.string.error_erase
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
