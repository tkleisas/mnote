package dev.mnote.core.data

import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewImageBlock
import java.time.Instant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class ImagePayloadTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)

    @Test
    fun `image payload round-trips placement and bytes`() {
        val image = NewImageBlock(
            x = 10f,
            y = 20f,
            width = 300f,
            height = 400f,
            png = png,
            rotationDegrees = 45f
        )

        val decoded = ImagePayloadCodec.decode(ImagePayloadCodec.encode(image))

        assertEquals(image.x, decoded.x)
        assertEquals(image.height, decoded.height)
        assertEquals(45f, decoded.rotationDegrees)
        assertContentEquals(png, decoded.png)
    }

    @Test
    fun `stored images encode with the same payload`() {
        val image = ImageBlock(
            id = ItemId("image-1"),
            z = 2,
            x = 1f,
            y = 2f,
            width = 30f,
            height = 40f,
            png = png,
            createdAt = Instant.EPOCH,
            rotationDegrees = 30f
        )

        val decoded = ImagePayloadCodec.decode(ImagePayloadCodec.encode(image))

        assertEquals(image.width, decoded.width)
        assertEquals(30f, decoded.rotationDegrees)
        assertContentEquals(png, decoded.png)
    }

    @Test
    fun `asset payload stores only the hash`() {
        val image = NewImageBlock(
            x = 1f,
            y = 2f,
            width = 30f,
            height = 40f,
            png = png
        )

        val decoded = ImagePayloadCodec.decode(
            ImagePayloadCodec.encode(image, asset = "abc123")
        )

        assertEquals("abc123", decoded.asset)
        assertNull(decoded.png)
    }
}
