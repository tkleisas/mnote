@file:Suppress("CyclomaticComplexMethod", "MagicNumber", "NestedBlockDepth", "ReturnCount")

package dev.mnote.app.recognition

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Converts a formula photo/screenshot into the 384x384 NCHW tensor expected by
 * Pix2Text-MFR. A conservative content crop removes page margins before the
 * image is resized; the model is trained on tightly framed formula images.
 */
internal object MathImagePreprocessor {
    const val INPUT_SIZE = 384
    private const val CONTENT_THRESHOLD = 235

    fun toInput(bitmap: Bitmap): FloatArray {
        val cropped = cropToContent(bitmap)
        val scaled = Bitmap.createScaledBitmap(cropped, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val plane = INPUT_SIZE * INPUT_SIZE
        val input = FloatArray(3 * plane)
        pixels.forEachIndexed { index, pixel ->
            input[index] = ((pixel shr 16) and 0xFF) / 127.5f - 1f
            input[plane + index] = ((pixel shr 8) and 0xFF) / 127.5f - 1f
            input[2 * plane + index] = (pixel and 0xFF) / 127.5f - 1f
        }
        if (scaled !== cropped && scaled !== bitmap) scaled.recycle()
        if (cropped !== bitmap) cropped.recycle()
        return input
    }

    private fun cropToContent(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width < 2 || height < 2) return bitmap
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val pixel = pixels[row + x]
                if ((pixel ushr 24) < 16) continue
                val red = (pixel shr 16) and 0xFF
                val green = (pixel shr 8) and 0xFF
                val blue = pixel and 0xFF
                val luminance = (red * 299 + green * 587 + blue * 114) / 1000
                if (luminance < CONTENT_THRESHOLD) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return bitmap
        val margin = max(4, min(width, height) / 18)
        val cropLeft = (left - margin).coerceAtLeast(0)
        val cropTop = (top - margin).coerceAtLeast(0)
        val cropRight = (right + margin).coerceAtMost(width - 1)
        val cropBottom = (bottom + margin).coerceAtMost(height - 1)
        val cropWidth = cropRight - cropLeft + 1
        val cropHeight = cropBottom - cropTop + 1
        if (cropWidth < width / 8 || cropHeight < height / 8) return bitmap
        return Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropWidth, cropHeight)
    }
}
