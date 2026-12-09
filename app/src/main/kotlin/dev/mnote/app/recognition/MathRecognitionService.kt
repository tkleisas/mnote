package dev.mnote.app.recognition

import android.content.Context
import android.graphics.Bitmap

/**
 * On-device formula image recognition.
 *
 * Implementations must not upload the image. The first release uses a local
 * Pix2Text-MFR ONNX model that is downloaded only when the user asks for it.
 */
interface MathRecognitionService {
    fun isModelInstalled(): Boolean

    suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit)

    suspend fun recognize(bitmap: Bitmap): String
}

object MathRecognitionProvider {
    @Volatile
    private var service: Pix2TextMathRecognitionService? = null

    fun get(context: Context): Pix2TextMathRecognitionService {
        val existing = service
        if (existing != null) return existing
        return synchronized(this) {
            service ?: Pix2TextMathRecognitionService(context.applicationContext).also {
                service = it
            }
        }
    }
}
