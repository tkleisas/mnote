@file:Suppress("MagicNumber")

package dev.mnote.app.archive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface PdfImportStore {
    suspend fun import(source: Uri): NotebookSummary
}

/**
 * Imports a PDF as a notebook whose pages are full-page raster image blocks.
 * The original PDF is not embedded as vector data; it becomes a visible page
 * background that can be annotated and re-exported with the notebook.
 */
class AndroidPdfImportStore(
    context: Context,
    private val repository: NotebookRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PdfImportStore {
    private val contentResolver = context.applicationContext.contentResolver

    override suspend fun import(source: Uri): NotebookSummary = withContext(ioDispatcher) {
        val title = displayName(source)
        val now = Instant.now()
        val budget = PdfImportBudget()
        val created = contentResolver.openFileDescriptor(source, "r")?.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                require(renderer.pageCount > 0) { "The PDF has no pages" }
                require(renderer.pageCount <= MAX_PDF_PAGES) {
                    "The PDF has too many pages (limit $MAX_PDF_PAGES)"
                }
                val firstPageSpec = renderer.openPage(0).use { firstPage ->
                    PageSpec(firstPage.width.toFloat(), firstPage.height.toFloat())
                }
                val notebook = Notebook(
                    id = NotebookId(PDF_IMPORT_ID),
                    title = title,
                    pageSpec = firstPageSpec,
                    defaultTemplate = PageTemplate.BLANK,
                    createdAt = now,
                    updatedAt = now
                )
                repository.importNotebook(notebook, renderer.pageCount) { index ->
                    renderer.openPage(index).use { pdfPage ->
                        val rendered = renderPage(pdfPage, index, now)
                        budget.record(rendered.pixels, rendered.pngBytes)
                        rendered.page
                    }
                }
            }
        } ?: error("Could not open the PDF")

        NotebookSummary(
            id = created.notebook.id,
            title = created.notebook.title,
            updatedAt = created.notebook.updatedAt
        )
    }

    private data class RenderedPage(val page: Page, val pixels: Long, val pngBytes: Long)

    private fun renderPage(pdfPage: PdfRenderer.Page, index: Int, now: Instant): RenderedPage {
        val scale = minOf(
            RENDER_SCALE,
            MAX_BITMAP_DIMENSION / max(pdfPage.width, pdfPage.height).toFloat()
        )
        val width = (pdfPage.width * scale).roundToInt().coerceAtLeast(1)
        val height = (pdfPage.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.WHITE)
            val matrix = Matrix().apply { setScale(scale, scale) }
            pdfPage.render(
                bitmap,
                null,
                matrix,
                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
            )
            val png = ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
                output.toByteArray()
            }
            val page = Page(
                id = PageId(UUID.randomUUID().toString()),
                notebookId = NotebookId(PDF_IMPORT_ID),
                position = index,
                spec = PageSpec(pdfPage.width.toFloat(), pdfPage.height.toFloat()),
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = emptyList(),
                images = listOf(
                    ImageBlock(
                        id = ItemId(UUID.randomUUID().toString()),
                        z = 0,
                        x = 0f,
                        y = 0f,
                        width = pdfPage.width.toFloat(),
                        height = pdfPage.height.toFloat(),
                        png = png,
                        createdAt = now
                    )
                )
            )
            return RenderedPage(
                page = page,
                pixels = width.toLong() * height.toLong(),
                pngBytes = png.size.toLong()
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun displayName(source: Uri): String {
        val name = contentResolver.query(
            source,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        return name
            ?.removeSuffix(".pdf")
            ?.removeSuffix(".PDF")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Imported PDF"
    }

    private companion object {
        const val PDF_IMPORT_ID = "pdf-import"
        const val RENDER_SCALE = 2f
        const val MAX_BITMAP_DIMENSION = 4096f
        const val MAX_PDF_PAGES = 100
        const val PNG_QUALITY = 100
    }
}

internal class PdfImportBudget(
    private val maxPixels: Long = 80_000_000L,
    private val maxPngBytes: Long = 128L * 1024 * 1024
) {
    private var totalPixels = 0L
    private var totalPngBytes = 0L

    fun record(pixels: Long, pngBytes: Long) {
        require(pixels >= 0 && pngBytes >= 0) { "PDF import budget inputs must be non-negative" }
        totalPixels += pixels
        totalPngBytes += pngBytes
        require(totalPixels <= maxPixels && totalPngBytes <= maxPngBytes) {
            "The PDF is too large to import safely; split it into smaller files"
        }
    }
}
