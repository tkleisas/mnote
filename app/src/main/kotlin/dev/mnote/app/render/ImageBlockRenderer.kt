package dev.mnote.app.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId

internal object ImageBlockRenderer {
    private const val CACHE_SIZE = 4

    private val cache = LruCache<ItemId, Bitmap>(CACHE_SIZE)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, images: List<ImageBlock>, scale: Float) {
        images.forEach { image ->
            val bitmap = cache.get(image.id) ?: decode(image.png)?.also {
                cache.put(image.id, it)
            }
            if (bitmap != null) {
                canvas.save()
                canvas.rotate(
                    image.rotationDegrees,
                    (image.x + image.width / 2f) * scale,
                    (image.y + image.height / 2f) * scale
                )
                canvas.drawBitmap(
                    bitmap,
                    null,
                    RectF(
                        image.x * scale,
                        image.y * scale,
                        (image.x + image.width) * scale,
                        (image.y + image.height) * scale
                    ),
                    paint
                )
                canvas.restore()
            }
        }
    }

    private fun decode(png: ByteArray): Bitmap? =
        runCatching { BitmapFactory.decodeByteArray(png, 0, png.size) }.getOrNull()
}
