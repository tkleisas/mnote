package dev.mnote.app.recognition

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

    suspend fun deleteModel() = Unit

    suspend fun recognize(bitmap: Bitmap): String
}
