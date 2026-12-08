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
import dev.mnote.core.model.NotebookId

@Composable
fun MnoteApp() {
    val application = LocalContext.current.applicationContext as MnoteApplication
    val repository = application.container.notebookRepository
    var openNotebookId by rememberSaveable { mutableStateOf<String?>(null) }

    val notebookId = openNotebookId
    if (notebookId == null) {
        LibraryScreen(
            repository = repository,
            onOpenNotebook = { openNotebookId = it.value }
        )
    } else {
        EditorScreen(
            notebookId = NotebookId(notebookId),
            repository = repository,
            onBack = { openNotebookId = null }
        )
    }
}
