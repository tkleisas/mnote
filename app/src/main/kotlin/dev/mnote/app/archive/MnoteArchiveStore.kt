package dev.mnote.app.archive

import android.content.Context
import android.net.Uri
import dev.mnote.core.data.MnoteArchiveCodec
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
    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver

    override suspend fun export(notebookId: NotebookId, destination: Uri) {
        val notebook = withContext(ioDispatcher) {
            repository.getNotebook(notebookId)
                ?: error("Notebook ${notebookId.value} does not exist")
        }
        val summaries = withContext(ioDispatcher) {
            repository.listPageSummaries(notebookId)
        }
        withContext(computeDispatcher) {
            val output = contentResolver.openOutputStream(destination)
                ?: error("Could not open $destination for writing")
            output.use {
                MnoteArchiveCodec.encodeToStreaming(
                    notebook = notebook,
                    pageCount = summaries.size,
                    pageProvider = { index ->
                        val summary = summaries[index]
                        repository.getPage(summary.id)
                            ?: error("Notebook page ${summary.id.value} does not exist")
                    },
                    output = it
                )
            }
        }
    }

    override suspend fun import(source: Uri): NotebookSummary {
        val created = withContext(computeDispatcher) {
            val input = contentResolver.openInputStream(source)
                ?: error("Could not open $source for reading")
            MnoteArchiveCodec.open(input, appContext.cacheDir).use { reader ->
                repository.importNotebook(reader.notebook, reader.pageCount) { index ->
                    reader.readNextPage()
                        ?: error("Notebook archive is missing page ${index + 1}")
                }
            }
        }
        return NotebookSummary(
            id = created.notebook.id,
            title = created.notebook.title,
            updatedAt = created.notebook.updatedAt
        )
    }
}
