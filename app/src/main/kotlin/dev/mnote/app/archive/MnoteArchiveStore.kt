package dev.mnote.app.archive

import android.content.Context
import android.net.Uri
import dev.mnote.core.data.MnoteArchiveCodec
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface MnoteArchiveStore {
    suspend fun export(notebookId: NotebookId, destination: Uri)

    suspend fun import(source: Uri): NotebookSummary
}

class AndroidMnoteArchiveStore(
    context: Context,
    private val repository: NotebookRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : MnoteArchiveStore {
    private val contentResolver = context.applicationContext.contentResolver

    override suspend fun export(notebookId: NotebookId, destination: Uri) {
        val notebook = withContext(ioDispatcher) {
            repository.getNotebook(notebookId)
                ?: error("Notebook ${notebookId.value} does not exist")
        }
        val pages = withContext(ioDispatcher) { repository.listPages(notebookId) }
        val archive = NotebookArchive(notebook, pages)
        withContext(computeDispatcher) {
            val output = contentResolver.openOutputStream(destination)
                ?: error("Could not open $destination for writing")
            output.use { MnoteArchiveCodec.encodeTo(archive, it) }
        }
    }

    override suspend fun import(source: Uri): NotebookSummary {
        val archive = withContext(computeDispatcher) {
            val input = contentResolver.openInputStream(source)
                ?: error("Could not open $source for reading")
            input.use { MnoteArchiveCodec.decodeFrom(it) }
        }
        val created = withContext(ioDispatcher) { repository.importNotebook(archive) }
        return NotebookSummary(
            id = created.notebook.id,
            title = created.notebook.title,
            updatedAt = created.notebook.updatedAt
        )
    }
}
