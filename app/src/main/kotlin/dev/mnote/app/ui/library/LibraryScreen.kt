package dev.mnote.app.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mnote.app.R
import dev.mnote.app.archive.MnoteArchiveStore
import dev.mnote.app.archive.PdfImportStore
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.format.formatUpdatedAt
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary

private data class LibraryCallbacks(
    val onOpenNotebook: (NotebookId) -> Unit,
    val onCreateNotebook: () -> Unit,
    val onRenameNotebook: (NotebookSummary) -> Unit,
    val onDeleteNotebook: (NotebookSummary) -> Unit,
    val onBackUpNotebook: (NotebookSummary) -> Unit
)

@Suppress("LongMethod", "CyclomaticComplexMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: NotebookRepository,
    settingsRepository: SettingsRepository,
    archiveStore: MnoteArchiveStore,
    pdfImportStore: PdfImportStore,
    onOpenNotebook: (NotebookId) -> Unit,
    onOpenSettings: () -> Unit
) {
    val viewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.factory(
            repository = repository,
            settingsRepository = settingsRepository,
            archiveStore = archiveStore,
            pdfImportStore = pdfImportStore
        )
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var exportingNotebook by remember { mutableStateOf<NotebookSummary?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importArchive(uri)
        }
    }
    val pdfImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importPdf(uri)
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val notebook = exportingNotebook
        if (uri != null && notebook != null) {
            viewModel.exportArchive(notebook.id, uri)
        }
        exportingNotebook = null
    }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    LaunchedEffect(state.createdNotebookId) {
        val createdId = state.createdNotebookId
        if (createdId != null) {
            onOpenNotebook(createdId)
            viewModel.consumeCreatedNotebook()
        }
    }

    LaunchedEffect(state.importedNotebookId) {
        val importedId = state.importedNotebookId
        if (importedId != null) {
            onOpenNotebook(importedId)
            viewModel.consumeImportedNotebook()
        }
    }

    val importedMessage = stringResource(R.string.backup_imported)
    val savedMessage = stringResource(R.string.backup_saved)
    val importFailedMessage = stringResource(R.string.backup_import_failed)
    val exportFailedMessage = stringResource(R.string.backup_failed)
    val pdfImportedMessage = stringResource(R.string.pdf_imported)
    val pdfFailedMessage = stringResource(R.string.pdf_import_failed)
    LaunchedEffect(state.archiveStatus) {
        val message = when (state.archiveStatus) {
            ArchiveStatus.IMPORT_SUCCESS -> importedMessage
            ArchiveStatus.EXPORT_SUCCESS -> savedMessage
            ArchiveStatus.PDF_IMPORT_SUCCESS -> pdfImportedMessage
            ArchiveStatus.IMPORT_FAILED -> importFailedMessage
            ArchiveStatus.EXPORT_FAILED -> exportFailedMessage
            ArchiveStatus.PDF_IMPORT_FAILED -> pdfFailedMessage
            else -> null
        }
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeArchiveStatus()
        }
    }

    var notebookAction by remember { mutableStateOf<NotebookAction?>(null) }

    Scaffold(
        topBar = {
            LibraryTopBar(
                onImport = {
                    importLauncher.launch(
                        arrayOf("application/zip", "application/octet-stream")
                    )
                },
                onImportPdf = { pdfImportLauncher.launch(arrayOf("application/pdf")) },
                onOpenSettings = onOpenSettings
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            NewNotebookButton(onClick = { showCreateDialog = true })
        }
    ) { padding ->
        LibraryBody(
            state = state,
            callbacks = LibraryCallbacks(
                onOpenNotebook = onOpenNotebook,
                onCreateNotebook = { showCreateDialog = true },
                onRenameNotebook = { notebookAction = NotebookAction.Rename(it) },
                onDeleteNotebook = { notebookAction = NotebookAction.Delete(it) },
                onBackUpNotebook = { notebook ->
                    exportingNotebook = notebook
                    exportLauncher.launch(suggestedArchiveName(notebook.title))
                }
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }

    LibraryDialogHost(
        showCreate = showCreateDialog,
        action = notebookAction,
        viewModel = viewModel,
        onDismiss = {
            showCreateDialog = false
            notebookAction = null
        }
    )
}

private sealed interface NotebookAction {
    data class Rename(val notebook: NotebookSummary) : NotebookAction
    data class Delete(val notebook: NotebookSummary) : NotebookAction
}

@Composable
private fun LibraryDialogHost(
    showCreate: Boolean,
    action: NotebookAction?,
    viewModel: LibraryViewModel,
    onDismiss: () -> Unit
) {
    if (showCreate) {
        NotebookTitleDialog(
            initialTitle = "",
            heading = R.string.new_notebook,
            confirmLabel = R.string.create,
            onConfirm = {
                viewModel.createNotebook(it)
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
    when (action) {
        is NotebookAction.Rename -> NotebookTitleDialog(
            initialTitle = action.notebook.title,
            heading = R.string.rename_notebook,
            confirmLabel = R.string.rename,
            onConfirm = {
                viewModel.renameNotebook(action.notebook.id, it)
                onDismiss()
            },
            onDismiss = onDismiss
        )

        is NotebookAction.Delete -> DeleteNotebookDialog(
            notebook = action.notebook,
            onConfirm = {
                viewModel.deleteNotebook(action.notebook.id)
                onDismiss()
            },
            onDismiss = onDismiss
        )

        null -> Unit
    }
}

@Composable
private fun DeleteNotebookDialog(notebook: NotebookSummary, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_notebook_title)) },
        text = {
            Text(
                stringResource(
                    R.string.delete_notebook_message,
                    notebook.title
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(onImport: () -> Unit, onImportPdf: () -> Unit, onOpenSettings: () -> Unit) {
    TopAppBar(
        title = { Text(stringResource(R.string.library_title)) },
        actions = {
            TextButton(onClick = onImport) {
                Text(stringResource(R.string.import_backup))
            }
            TextButton(onClick = onImportPdf) {
                Text(stringResource(R.string.import_pdf))
            }
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.settings))
            }
        }
    )
}

@Composable
private fun NewNotebookButton(onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = {
            Text(
                text = "+",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = { Text(stringResource(R.string.new_notebook)) }
    )
}

@Composable
private fun LibraryBody(state: LibraryUiState, callbacks: LibraryCallbacks, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            state.notebooks.isEmpty() -> EmptyLibrary(
                onCreateNotebook = callbacks.onCreateNotebook,
                modifier = Modifier.align(Alignment.Center)
            )

            else -> NotebookList(
                notebooks = state.notebooks,
                onOpenNotebook = callbacks.onOpenNotebook,
                onRenameNotebook = callbacks.onRenameNotebook,
                onDeleteNotebook = callbacks.onDeleteNotebook,
                onBackUpNotebook = callbacks.onBackUpNotebook
            )
        }

        if (
            state.archiveStatus == ArchiveStatus.IMPORTING ||
            state.archiveStatus == ArchiveStatus.EXPORTING ||
            state.archiveStatus == ArchiveStatus.PDF_IMPORTING
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.08f))
            ) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }

        state.error?.let { error ->
            Text(
                text = stringResource(error.messageRes()),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun NotebookList(
    notebooks: List<NotebookSummary>,
    onOpenNotebook: (NotebookId) -> Unit,
    onRenameNotebook: (NotebookSummary) -> Unit,
    onDeleteNotebook: (NotebookSummary) -> Unit,
    onBackUpNotebook: (NotebookSummary) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = notebooks,
            key = { it.id.value }
        ) { notebook ->
            NotebookCard(
                notebook = notebook,
                onClick = { onOpenNotebook(notebook.id) },
                onRename = { onRenameNotebook(notebook) },
                onDelete = { onDeleteNotebook(notebook) },
                onBackUp = { onBackUpNotebook(notebook) }
            )
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun NotebookCard(
    notebook: NotebookSummary,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onBackUp: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val menuLabel = stringResource(R.string.notebook_menu)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notebook.title,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.updated_on,
                        formatUpdatedAt(notebook.updatedAt)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                TextButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.semantics {
                        contentDescription = menuLabel
                    }
                ) {
                    Text("⋮")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rename)) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.backup_notebook)) },
                        onClick = {
                            menuExpanded = false
                            onBackUp()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary(onCreateNotebook: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.welcome_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.empty_library_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Card {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.welcome_step_create),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(R.string.welcome_step_write),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = stringResource(R.string.welcome_step_present),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onCreateNotebook) {
            Text(stringResource(R.string.create_first_notebook))
        }
    }
}

@Composable
private fun NotebookTitleDialog(
    initialTitle: String,
    heading: Int,
    confirmLabel: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by rememberSaveable(initialTitle) { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(heading)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.notebook_title_label)) },
                placeholder = { Text(stringResource(R.string.notebook_title_hint)) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank()
            ) {
                Text(stringResource(confirmLabel))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private fun LibraryError.messageRes(): Int = when (this) {
    LibraryError.LOAD_FAILED -> R.string.error_load
    LibraryError.CREATE_FAILED -> R.string.error_create
    LibraryError.DELETE_FAILED -> R.string.error_delete
    LibraryError.RENAME_FAILED -> R.string.error_rename
    LibraryError.ARCHIVE_FAILED -> R.string.backup_failed
}

private fun suggestedArchiveName(title: String): String {
    val base = title
        .ifBlank { "mnote" }
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    return "$base.mnote"
}
