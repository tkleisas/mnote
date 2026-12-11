package dev.mnote.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBlockRendererTest {
    @Test
    fun rotationUsesTheImageCenter() {
        val bitmap = Bitmap.createBitmap(140, 120, Bitmap.Config.ARGB_8888)
        val image = ImageBlock(
            id = ItemId("image-rotate"),
            z = 0,
            x = 20f,
            y = 30f,
            width = 80f,
            height = 20f,
            png = greenPng(),
            createdAt = Instant.EPOCH,
            rotationDegrees = 90f
        )

        ImageBlockRenderer.draw(Canvas(bitmap), listOf(image), scale = 1f)

        assertEquals(Color.GREEN, bitmap.getPixel(60, 20))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(80, 40))
    }

    private fun greenPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.GREEN)
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
