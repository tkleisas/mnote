package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import java.time.Instant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class ImageBlockTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

    private fun image() = ImageBlock(
        id = ItemId("image"),
        z = 0,
        x = 10f,
        y = 20f,
        width = 100f,
        height = 200f,
        png = png,
        createdAt = Instant.EPOCH
    )

    private fun newImage() = NewImageBlock(
        x = 10f,
        y = 20f,
        width = 100f,
        height = 200f,
        png = png
    )

    @Test
    fun `images retain placement and png data`() {
        val image = image()
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            images = listOf(image)
        )

        assertEquals(image, page.images.single())
        assertContentEquals(png, image.png)
        assertContentEquals(png, newImage().png)
    }

    @Test
    fun `images reject invalid geometry and empty data`() {
        shouldThrow<IllegalArgumentException> {
            image().copy(z = -1)
        }
        shouldThrow<IllegalArgumentException> {
            image().copy(x = Float.NaN)
        }
        shouldThrow<IllegalArgumentException> {
            image().copy(width = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            image().copy(height = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            image().copy(png = byteArrayOf())
        }
        shouldThrow<IllegalArgumentException> {
            newImage().copy(width = 0f)
        }
        shouldThrow<IllegalArgumentException> {
            newImage().copy(png = byteArrayOf())
        }
    }
}
