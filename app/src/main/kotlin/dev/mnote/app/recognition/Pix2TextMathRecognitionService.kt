@file:Suppress("TooGenericExceptionCaught")

package dev.mnote.app.recognition

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class Pix2TextMathRecognitionService(context: Context) : MathRecognitionService {
    private val appContext = context.applicationContext
    private val modelStore = Pix2TextModelStore(appContext)
    private val tokenizer by lazy { ByteLevelTokenizer.fromAssets(appContext) }
    private val recognizerMutex = Mutex()
    private var recognizer: Pix2TextRecognizer? = null

    override fun isModelInstalled(): Boolean = modelStore.isInstalled()

    override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) {
        recognizerMutex.withLock {
            modelStore.download(onProgress)
        }
    }

    override suspend fun deleteModel() {
        recognizerMutex.withLock {
            recognizer?.close()
            recognizer = null
            modelStore.delete()
        }
    }

    override suspend fun recognize(bitmap: Bitmap): String = try {
        recognizerMutex.withLock {
            (recognizer ?: Pix2TextRecognizer(modelStore, tokenizer).also { recognizer = it })
                .recognize(bitmap)
        }
    } catch (error: MathRecognitionException) {
        throw error
    } catch (error: Exception) {
        throw MathRecognitionException("Recognition failed", error)
    }
}
