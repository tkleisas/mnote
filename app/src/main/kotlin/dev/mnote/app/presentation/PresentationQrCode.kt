package dev.mnote.app.presentation

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

internal object PresentationQrCode {
    private const val QR_MARGIN = 1

    fun encode(url: String, size: Int = DEFAULT_SIZE): BitMatrix {
        require(size > 0) { "QR size must be positive" }
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to QR_MARGIN
        )
        return QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size, hints)
    }

    fun image(url: String, size: Int = DEFAULT_SIZE): ImageBitmap {
        val matrix = encode(url, size)
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) {
                    AndroidColor.BLACK
                } else {
                    AndroidColor.WHITE
                }
            }
        }
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        return bitmap.asImageBitmap()
    }

    const val DEFAULT_SIZE: Int = 512
}
