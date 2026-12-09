package dev.mnote.app.export

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.net.Uri
import dev.mnote.app.render.PageCanvasPainter
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface NotebookPdfExporter {
    suspend fun export(notebookId: NotebookId, title: String, destination: Uri, showMeasurements: Boolean = true)
}

class AndroidNotebookPdfExporter(
    private val context: Context,
    private val repository: NotebookRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : NotebookPdfExporter {
    override suspend fun export(notebookId: NotebookId, title: String, destination: Uri, showMeasurements: Boolean) =
        withContext(dispatcher) {
            val pages = repository.listPages(notebookId)
            require(pages.isNotEmpty()) { "Notebook $title has no pages" }

            val output = context.contentResolver.openOutputStream(destination)
                ?: error("Could not open $destination for writing")
            val document = PdfDocument()
            try {
                output.use { stream ->
                    pages.forEachIndexed { index, page ->
                        val info = PdfDocument.PageInfo.Builder(
                            page.spec.widthPt.roundToInt(),
                            page.spec.heightPt.roundToInt(),
                            index + 1
                        ).create()
                        val pdfPage = document.startPage(info)
                        PageCanvasPainter.draw(
                            pdfPage.canvas,
                            page,
                            showMeasurements = showMeasurements
                        )
                        document.finishPage(pdfPage)
                    }
                    document.writeTo(stream)
                }
            } finally {
                document.close()
            }
        }
}
