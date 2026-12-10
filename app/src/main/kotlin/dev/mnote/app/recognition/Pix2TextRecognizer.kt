@file:Suppress("LongMethod", "MagicNumber")

package dev.mnote.app.recognition

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import java.io.IOException
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MathRecognitionException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Pix2Text-MFR int8 inference.
 *
 * Encoder + first decoder + decoder-with-past are separate ONNX graphs. Greedy
 * decoding is enough for interactive use and keeps latency predictable on the
 * tablet CPU.
 */
internal class Pix2TextRecognizer(
    private val modelStore: Pix2TextModelStore,
    private val tokenizer: ByteLevelTokenizer
) {
    private val environment = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val mutex = Mutex()

    private val encoder = lazy { createSession("encoder_model_quantized.onnx") }
    private val decoder = lazy { createSession("decoder_model_quantized.onnx") }
    private val decoderWithPast =
        lazy { createSession("decoder_with_past_model_quantized.onnx") }

    suspend fun recognize(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        mutex.withLock { recognizeLocked(bitmap) }
    }

    fun close() {
        if (encoder.isInitialized()) encoder.value.close()
        if (decoder.isInitialized()) decoder.value.close()
        if (decoderWithPast.isInitialized()) decoderWithPast.value.close()
        options.close()
    }

    private fun createSession(fileName: String): OrtSession {
        val file = modelStore.file(fileName)
        if (!file.isFile) {
            throw MathRecognitionException("Recognition model file is missing: $fileName")
        }
        return environment.createSession(file.absolutePath, options)
    }

    private fun recognizeLocked(bitmap: Bitmap): String {
        if (!modelStore.isInstalled()) {
            throw MathRecognitionException("Recognition model is not installed")
        }
        val input = MathImagePreprocessor.toInput(bitmap)
        val pixelTensor = OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(
                1,
                3,
                MathImagePreprocessor.INPUT_SIZE.toLong(),
                MathImagePreprocessor.INPUT_SIZE.toLong()
            )
        )
        val firstResult: OrtSession.Result
        try {
            val encoderResult = encoder.value.run(mapOf("pixel_values" to pixelTensor))
            firstResult = encoderResult.use { result ->
                val hidden = result.get("last_hidden_state").orElseThrow() as OnnxTensor
                val startTensor = tokenTensor(START_TOKEN)
                try {
                    decoder.value.run(
                        mapOf(
                            "input_ids" to startTensor,
                            "encoder_hidden_states" to hidden
                        )
                    )
                } finally {
                    startTensor.close()
                }
            }
        } finally {
            pixelTensor.close()
        }

        var pastResult: OrtSession.Result? = null
        try {
            val firstLogits = firstResult.get("logits").orElseThrow() as OnnxTensor
            var token = argmax(firstLogits)
            val ids = ArrayList<Int>(128)
            while (token != EOS_TOKEN && ids.size < MAX_TOKENS) {
                ids += token
                val inputTensor = tokenTensor(token.toLong())
                val inputs = HashMap<String, OnnxTensor>(25)
                inputs["input_ids"] = inputTensor
                for (layer in 0 until DECODER_LAYERS) {
                    val decoderSource = pastResult ?: firstResult
                    inputs["past_key_values.$layer.decoder.key"] =
                        decoderSource.get("present.$layer.decoder.key").orElseThrow()
                            as OnnxTensor
                    inputs["past_key_values.$layer.decoder.value"] =
                        decoderSource.get("present.$layer.decoder.value").orElseThrow()
                            as OnnxTensor
                    inputs["past_key_values.$layer.encoder.key"] =
                        firstResult.get("present.$layer.encoder.key").orElseThrow()
                            as OnnxTensor
                    inputs["past_key_values.$layer.encoder.value"] =
                        firstResult.get("present.$layer.encoder.value").orElseThrow()
                            as OnnxTensor
                }
                val nextResult = try {
                    decoderWithPast.value.run(inputs)
                } finally {
                    inputTensor.close()
                }
                pastResult?.close()
                pastResult = nextResult
                token = argmax(nextResult.get("logits").orElseThrow() as OnnxTensor)
            }
            return tokenizer.decode(ids)
        } finally {
            pastResult?.close()
            firstResult.close()
        }
    }

    private fun tokenTensor(token: Long): OnnxTensor = OnnxTensor.createTensor(
        environment,
        LongBuffer.wrap(longArrayOf(token)),
        longArrayOf(1, 1)
    )

    private fun argmax(logits: OnnxTensor): Int {
        val buffer = logits.floatBuffer
        var bestIndex = 0
        var best = buffer.get(0)
        for (index in 1 until buffer.limit()) {
            val value = buffer.get(index)
            if (value > best) {
                best = value
                bestIndex = index
            }
        }
        return bestIndex
    }

    private companion object {
        const val DECODER_LAYERS = 6
        const val START_TOKEN = 2L
        const val EOS_TOKEN = 2
        const val MAX_TOKENS = 256
    }
}
