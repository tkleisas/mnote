package dev.mnote.app.presentation

import android.graphics.Bitmap
import android.graphics.Canvas
import dev.mnote.app.render.PageCanvasPainter
import dev.mnote.core.model.Page
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

class PageSnapshotRenderer(private val scale: Float = DEFAULT_SCALE) {
    @Suppress("DEPRECATION")
    fun render(page: Page, showMeasurements: Boolean = true): ByteArray = renderBitmap(
        page = page,
        format = Bitmap.CompressFormat.WEBP,
        quality = WEBP_QUALITY,
        showMeasurements = showMeasurements
    )

    fun renderPng(page: Page, showMeasurements: Boolean = true): ByteArray = renderBitmap(
        page = page,
        format = Bitmap.CompressFormat.PNG,
        quality = 100,
        showMeasurements = showMeasurements
    )

    private fun renderBitmap(
        page: Page,
        format: Bitmap.CompressFormat,
        quality: Int,
        showMeasurements: Boolean
    ): ByteArray {
        val width = ceil(page.spec.widthPt * scale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            PageCanvasPainter.draw(Canvas(bitmap), page, scale, showMeasurements)
            val output = ByteArrayOutputStream()
            bitmap.compress(format, quality, output)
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
