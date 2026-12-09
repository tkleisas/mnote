@file:Suppress("TooGenericExceptionCaught")

package dev.mnote.app.recognition

import android.content.Context
import android.graphics.Bitmap

class Pix2TextMathRecognitionService(context: Context) : MathRecognitionService {
    private val appContext = context.applicationContext
    private val modelStore = Pix2TextModelStore(appContext)
    private val tokenizer by lazy { ByteLevelTokenizer.fromAssets(appContext) }
    private val recognizer by lazy { Pix2TextRecognizer(modelStore, tokenizer) }

    override fun isModelInstalled(): Boolean = modelStore.isInstalled()

    override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) {
        modelStore.download(onProgress)
    }

    override suspend fun recognize(bitmap: Bitmap): String = try {
        recognizer.recognize(bitmap)
    } catch (error: MathRecognitionException) {
        throw error
    } catch (error: Exception) {
        throw MathRecognitionException("Recognition failed", error)
    }
}
