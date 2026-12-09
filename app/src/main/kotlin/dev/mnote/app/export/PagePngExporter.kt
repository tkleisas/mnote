package dev.mnote.app.export

import android.content.Context
import android.net.Uri
import dev.mnote.app.presentation.PageSnapshotRenderer
import dev.mnote.core.model.Page
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface PagePngExporter {
    suspend fun export(page: Page, destination: Uri, showMeasurements: Boolean = true)
}

class AndroidPagePngExporter(
    context: Context,
    private val renderer: PageSnapshotRenderer = PageSnapshotRenderer(scale = 2f),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PagePngExporter {
    private val contentResolver = context.applicationContext.contentResolver

    override suspend fun export(page: Page, destination: Uri, showMeasurements: Boolean) {
        val bytes = withContext(computeDispatcher) {
            renderer.renderPng(page, showMeasurements)
        }
        withContext(ioDispatcher) {
            val output = contentResolver.openOutputStream(destination)
                ?: error("Could not open $destination for writing")
            output.use { it.write(bytes) }
        }
    }
}
