package dev.mnote.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.mnote.app.MnoteApplication
import dev.mnote.app.ui.editor.EditorScreen
import dev.mnote.app.ui.library.LibraryScreen
import dev.mnote.app.ui.settings.SettingsScreen
import dev.mnote.core.model.NotebookId

@Composable
fun MnoteApp() {
    val application = LocalContext.current.applicationContext as MnoteApplication
    val repository = application.container.notebookRepository
    val settingsRepository = application.container.settingsRepository
    var openNotebookId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val notebookId = openNotebookId
    when {
        showSettings -> SettingsScreen(
            repository = settingsRepository,
            mathRecognitionService = application.container.mathRecognitionService,
            kernelService = application.container.kernelService,
            onBack = { showSettings = false }
        )

        notebookId == null -> LibraryScreen(
            repository = repository,
            settingsRepository = settingsRepository,
            archiveStore = application.container.archiveStore,
            pdfImportStore = application.container.pdfImportStore,
            onOpenNotebook = { openNotebookId = it.value },
            onOpenSettings = { showSettings = true }
        )

        else -> EditorScreen(
            notebookId = NotebookId(notebookId),
            repository = repository,
            pdfExporter = application.container.pdfExporter,
            pngExporter = application.container.pngExporter,
            settingsRepository = settingsRepository,
            mathRecognitionService = application.container.mathRecognitionService,
            recognitionSampleRecorder = application.container.recognitionSampleRecorder,
            kernelService = application.container.kernelService,
            onBack = { openNotebookId = null }
        )
    }
}
