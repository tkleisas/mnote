@file:Suppress("MagicNumber")

package dev.mnote.app.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageTemplate
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface NotebookPdfExporter {
    suspend fun export(notebookId: NotebookId, title: String, destination: Uri)
}

class AndroidNotebookPdfExporter(
    private val context: Context,
    private val repository: NotebookRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : NotebookPdfExporter {
    override suspend fun export(notebookId: NotebookId, title: String, destination: Uri) = withContext(dispatcher) {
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
                    PdfPagePainter.draw(pdfPage.canvas, page)
                    document.finishPage(pdfPage)
                }
                document.writeTo(stream)
            }
        } finally {
            document.close()
        }
    }
}

private object PdfPagePainter {
    private const val MM_TO_PT = 72f / 25.4f
    private const val GRID_SPACING_MM = 5f
    private const val LINE_SPACING_MM = 8f

    private val dotColor = Color.rgb(210, 204, 192)
    private val lineColor = Color.rgb(227, 221, 210)
    private val axisColor = Color.rgb(196, 189, 176)

    fun draw(canvas: Canvas, page: Page) {
        canvas.drawColor(Color.WHITE)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }

        when (page.background) {
            PageTemplate.BLANK -> Unit

            PageTemplate.DOTTED -> drawDots(canvas, page, fill)

            PageTemplate.GRID -> drawGrid(canvas, page, line)

            PageTemplate.LINED -> drawLines(canvas, page, line)

            PageTemplate.AXES -> {
                drawGrid(canvas, page, line)
                drawAxes(canvas, page)
            }
        }

        val renderer = CanvasStrokeRenderer.create()
        val identity = android.graphics.Matrix()
        page.inkStrokes.forEach { inkStroke ->
            inkStroke.toInkStroke()?.let { stroke ->
                renderer.draw(canvas, stroke, identity)
            }
        }
    }

    private fun drawDots(canvas: Canvas, page: Page, paint: Paint) {
        val step = GRID_SPACING_MM * MM_TO_PT
        var x = step
        while (x < page.spec.widthPt) {
            var y = step
            while (y < page.spec.heightPt) {
                canvas.drawCircle(x, y, 0.7f, paint)
                y += step
            }
            x += step
        }
    }

    private fun drawGrid(canvas: Canvas, page: Page, paint: Paint) {
        val step = GRID_SPACING_MM * MM_TO_PT
        var x = step
        while (x < page.spec.widthPt) {
            canvas.drawLine(x, 0f, x, page.spec.heightPt, paint)
            x += step
        }
        var y = step
        while (y < page.spec.heightPt) {
            canvas.drawLine(0f, y, page.spec.widthPt, y, paint)
            y += step
        }
    }

    private fun drawLines(canvas: Canvas, page: Page, paint: Paint) {
        val step = LINE_SPACING_MM * MM_TO_PT
        var y = step
        while (y < page.spec.heightPt) {
            canvas.drawLine(0f, y, page.spec.widthPt, y, paint)
            y += step
        }
    }

    private fun drawAxes(canvas: Canvas, page: Page) {
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawLine(
            page.spec.widthPt / 2f,
            0f,
            page.spec.widthPt / 2f,
            page.spec.heightPt,
            axis
        )
        canvas.drawLine(
            0f,
            page.spec.heightPt / 2f,
            page.spec.widthPt,
            page.spec.heightPt / 2f,
            axis
        )
    }
}
