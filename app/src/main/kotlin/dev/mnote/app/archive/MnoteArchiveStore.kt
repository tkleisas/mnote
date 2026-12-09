package dev.mnote.app.archive

import android.content.Context
import android.net.Uri
import dev.mnote.core.data.MnoteArchiveCodec
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import java.io.ByteArrayOutputStream
import java.io.InputStream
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
        val bytes = withContext(computeDispatcher) {
            MnoteArchiveCodec.encode(NotebookArchive(notebook, pages))
        }
        withContext(ioDispatcher) {
            val output = contentResolver.openOutputStream(destination)
                ?: error("Could not open $destination for writing")
            output.use { it.write(bytes) }
        }
    }

    override suspend fun import(source: Uri): NotebookSummary {
        val bytes = withContext(ioDispatcher) {
            val input = contentResolver.openInputStream(source)
                ?: error("Could not open $source for reading")
            input.use { it.readBounded(MnoteArchiveCodec.MAX_ARCHIVE_BYTES) }
        }
        val archive = withContext(computeDispatcher) {
            MnoteArchiveCodec.decode(bytes)
        }
        val created = withContext(ioDispatcher) { repository.importNotebook(archive) }
        return NotebookSummary(
            id = created.notebook.id,
            title = created.notebook.title,
            updatedAt = created.notebook.updatedAt
        )
    }

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
    }

    private fun InputStream.readBounded(limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            total += read
            require(total <= limit) { "Notebook archive is too large" }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
