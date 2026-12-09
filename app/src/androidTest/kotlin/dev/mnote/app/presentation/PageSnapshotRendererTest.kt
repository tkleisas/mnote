package dev.mnote.app.presentation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageSnapshotRendererTest {
    private val page = Page(
        id = PageId("page"),
        notebookId = NotebookId("notebook"),
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.BLANK,
        notes = "",
        inkStrokes = emptyList()
    )

    @Test
    fun pngExportWritesAPngFile() {
        val bytes = PageSnapshotRenderer(scale = 1f).renderPng(page)

        val signature = bytes.take(8).map { it.toInt() and 0xFF }
        assertEquals(listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), signature)
    }

    @Test
    fun webpExportStillWritesRiffData() {
        val bytes = PageSnapshotRenderer(scale = 1f).render(page)

        assertEquals("RIFF", bytes.take(4).map { it.toInt().toChar() }.joinToString(""))
    }

    @Test
    fun rasterPageImagesAreRenderedIntoTheSnapshot() {
        val source = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        Canvas(source).drawColor(Color.RED)
        val png = ByteArrayOutputStream().use { output ->
            source.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        source.recycle()
        val imagePage = page.copy(
            images = listOf(
                ImageBlock(
                    id = ItemId("image"),
                    z = 0,
                    x = 0f,
                    y = 0f,
                    width = page.spec.widthPt,
                    height = page.spec.heightPt,
                    png = png,
                    createdAt = Instant.EPOCH
                )
            )
        )

        val bytes = PageSnapshotRenderer(scale = 1f).renderPng(imagePage)
        val rendered = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

        assertEquals(Color.RED, rendered.getPixel(rendered.width / 2, rendered.height / 2))
    }
}
