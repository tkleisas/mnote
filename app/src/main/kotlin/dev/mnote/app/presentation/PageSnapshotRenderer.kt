package dev.mnote.app.presentation

import android.graphics.Bitmap
import android.graphics.Canvas
import dev.mnote.app.render.PageCanvasPainter
import dev.mnote.core.model.Page
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

class PageSnapshotRenderer(private val scale: Float = DEFAULT_SCALE) {
    @Suppress("DEPRECATION")
    fun render(page: Page): ByteArray {
        val width = ceil(page.spec.widthPt * scale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            PageCanvasPainter.draw(Canvas(bitmap), page, scale)
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.WEBP, WEBP_QUALITY, output)
            return output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        const val DEFAULT_SCALE: Float = 2f
        const val MIME_TYPE: String = "image/webp"
        private const val WEBP_QUALITY = 90
    }
}
