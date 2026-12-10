package dev.mnote.app.archive

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.mnote.core.data.SqlDelightNotebookRepository
import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.UuidIdGenerator
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidMnoteArchiveStoreTest {
    @Test
    fun exportAndImportRoundTripKeepsImageContent() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val driver = AndroidSqliteDriver(
            schema = MnoteDatabase.Schema,
            context = context,
            name = null
        )
        val database = MnoteDatabase(driver)
        val repository = SqlDelightNotebookRepository(
            database = database,
            idGenerator = UuidIdGenerator(),
            clock = Clock.systemUTC()
        )
        val file = File.createTempFile("mnote-archive-test", ".mnote", context.cacheDir)
        try {
            val now = Instant.now()
            val png = testPng()
            val notebook = Notebook(
                id = NotebookId("archive-source"),
                title = "Archive round trip",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = now,
                updatedAt = now
            )
            val sourcePage = Page(
                id = PageId("archive-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "notes",
                inkStrokes = emptyList(),
                images = listOf(
                    image("image-1", z = 0, png = png, createdAt = now),
                    image("image-2", z = 1, png = png, createdAt = now)
                )
            )
            val secondPage = sourcePage.copy(
                id = PageId("archive-page-2"),
                position = 1,
                notes = "second"
            )
            val created = repository.importNotebook(
                NotebookArchive(notebook, listOf(sourcePage, secondPage))
            )
            val store = AndroidMnoteArchiveStore(context, repository)

            store.export(created.notebook.id, Uri.fromFile(file))

            assertTrue(file.length() > 0)
            val imported = store.import(Uri.fromFile(file))
            val pages = repository.listPages(imported.id)
            assertEquals(2, pages.size)
            assertEquals(listOf(0, 1), pages.map { it.position })
            assertEquals(listOf("notes", "second"), pages.map { it.notes })
            val page = pages.first()
            assertEquals(2, page.images.size)
            assertEquals(listOf(0, 1), page.images.map { it.z })
            page.images.forEach { importedImage ->
                assertNotEquals(ItemId("image-1"), importedImage.id)
                assertArrayEquals(png, importedImage.png)
            }
        } finally {
            file.delete()
            driver.close()
        }
    }

    private fun image(id: String, z: Int, png: ByteArray, createdAt: Instant) = ImageBlock(
        id = ItemId(id),
        z = z,
        x = 0f,
        y = 0f,
        width = 100f,
        height = 100f,
        png = png,
        createdAt = createdAt
    )

    private fun testPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        try {
            for (y in 0 until bitmap.height step 8) {
                for (x in 0 until bitmap.width step 8) {
                    bitmap.setPixel(x, y, if ((x + y) % 16 == 0) Color.RED else Color.BLUE)
                }
            }
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
