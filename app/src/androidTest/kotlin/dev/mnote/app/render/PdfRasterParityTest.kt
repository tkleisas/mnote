package dev.mnote.app.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.mnote.app.export.AndroidNotebookPdfExporter
import dev.mnote.core.data.SqlDelightNotebookRepository
import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import dev.mnote.core.model.UuidIdGenerator
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfRasterParityTest {
    @Test
    fun exportedPdfRasterMatchesTheSharedPainter() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val driver = AndroidSqliteDriver(
            schema = MnoteDatabase.Schema,
            context = context,
            name = null
        )
        val repository = SqlDelightNotebookRepository(
            database = MnoteDatabase(driver),
            idGenerator = UuidIdGenerator(),
            clock = Clock.systemUTC()
        )
        val file = File.createTempFile("mnote-pdf-parity", ".pdf", context.cacheDir)
        try {
            val page = mixedPage()
            val notebook = Notebook(
                id = NotebookId("pdf-source"),
                title = "PDF parity",
                pageSpec = page.spec,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH
            )
            val created = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
            val exporter = AndroidNotebookPdfExporter(context, repository)
            exporter.export(created.notebook.id, "PDF parity", Uri.fromFile(file))

            val expected = renderPainter(page)
            val actual = renderPdf(file, page.spec)
            try {
                val meanDifference = meanChannelDifference(expected, actual)
                assertTrue(
                    "PDF raster differs too much from the shared painter: $meanDifference",
                    meanDifference < 12.0
                )
            } finally {
                expected.recycle()
                actual.recycle()
            }
        } finally {
            file.delete()
            driver.close()
        }
    }

    private fun renderPainter(page: Page): Bitmap {
        val bitmap = Bitmap.createBitmap(
            page.spec.widthPt.toInt(),
            page.spec.heightPt.toInt(),
            Bitmap.Config.ARGB_8888
        )
        PageCanvasPainter.draw(Canvas(bitmap), page, scale = 1f, showMeasurements = true)
        return bitmap
    }

    private fun renderPdf(file: File, spec: PageSpec): Bitmap {
        val bitmap = Bitmap.createBitmap(
            spec.widthPt.toInt(),
            spec.heightPt.toInt(),
            Bitmap.Config.ARGB_8888
        )
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(0).use { page ->
                    bitmap.eraseColor(Color.WHITE)
                    page.render(
                        bitmap,
                        null,
                        null,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                }
            }
        }
        return bitmap
    }

    private fun meanChannelDifference(first: Bitmap, second: Bitmap): Double {
        require(first.width == second.width && first.height == second.height)
        var total = 0L
        for (y in 0 until first.height) {
            for (x in 0 until first.width) {
                val a = first.getPixel(x, y)
                val b = second.getPixel(x, y)
                total += abs(Color.red(a) - Color.red(b)).toLong()
                total += abs(Color.green(a) - Color.green(b)).toLong()
                total += abs(Color.blue(a) - Color.blue(b)).toLong()
            }
        }
        return total.toDouble() / (first.width * first.height * 3)
    }

    private fun mixedPage(): Page {
        val now = Instant.EPOCH
        val ink = InkStroke(
            id = ItemId("ink"),
            z = 1,
            input = encodedLine(),
            brush = BrushSpec(
                colorArgb = Color.BLACK,
                sizePt = 6f,
                epsilon = 0.1f
            ),
            createdAt = now
        )
        return Page(
            id = PageId("page"),
            notebookId = NotebookId("pdf-source"),
            position = 0,
            spec = PageSpec(400f, 300f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(ink),
            mathBlocks = listOf(
                MathBlock(
                    id = ItemId("math"),
                    z = 3,
                    x = 200f,
                    y = 20f,
                    width = 150f,
                    height = 60f,
                    latex = "x^2",
                    svg = "<svg width=\"150\" height=\"60\"><rect width=\"150\" height=\"60\" fill=\"#1565c0\"/></svg>",
                    svgWidth = 150f,
                    svgHeight = 60f,
                    createdAt = now
                )
            ),
            shapes = listOf(
                GeometryShape(
                    id = ItemId("shape"),
                    z = 2,
                    kind = GeometryKind.RECTANGLE,
                    points = listOf(ShapePoint(10f, 10f), ShapePoint(120f, 80f)),
                    style = GeometryStyle(
                        strokeColorArgb = Color.RED,
                        strokeWidthPt = 3f
                    ),
                    createdAt = now
                )
            ),
            images = listOf(
                ImageBlock(
                    id = ItemId("image"),
                    z = 0,
                    x = 20f,
                    y = 100f,
                    width = 80f,
                    height = 80f,
                    png = testPng(),
                    createdAt = now
                )
            )
        )
    }

    private fun encodedLine(): ByteArray {
        val batch = MutableStrokeInputBatch()
        listOf(20f, 60f, 100f, 140f, 180f).forEachIndexed { index, x ->
            batch.add(InputToolType.STYLUS, x, 50f, index.toLong())
        }
        return ByteArrayOutputStream().use { output ->
            batch.encode(output)
            output.toByteArray()
        }
    }

    private fun testPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.GREEN)
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
