@file:Suppress("CyclomaticComplexMethod", "LongMethod", "MagicNumber")

package dev.mnote.app.recognition

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Pix2TextModelFile(val name: String, val bytes: Long, val sha256: String)

internal object Pix2TextModel {
    const val DIRECTORY = "pix2text-mfr-int8"
    const val BASE_URL =
        "https://huggingface.co/allahurodrigues/pix2text-mfr-int8-kv/resolve/main/"
    const val TOKENS_ASSET = "mathrec/pix2text-mfr-int8/tokens.txt"
    const val LICENSE_ASSET = "mathrec/pix2text-mfr-int8/LICENSE"

    val files = listOf(
        Pix2TextModelFile(
            name = "encoder_model_quantized.onnx",
            bytes = 23_895_824L,
            sha256 = "7a1a0b2152f4b2fc0ab86ca1de47224724e4198ba237f3d75650175427184d12"
        ),
        Pix2TextModelFile(
            name = "decoder_model_quantized.onnx",
            bytes = 9_294_554L,
            sha256 = "e13b85a47701d8a45754a92109eea0e064d167808f34b64e3ee4a58d672d106d"
        ),
        Pix2TextModelFile(
            name = "decoder_with_past_model_quantized.onnx",
            bytes = 8_021_211L,
            sha256 = "8c872acc11d0d8dbb7a07f1da49942456c5cdd5c2fda90fdea2b56c7a35af8e1"
        )
    )

    val totalBytes: Long = files.sumOf { it.bytes }
}

class Pix2TextModelStore(context: Context) {
    private val appContext = context.applicationContext
    private val directory: File = File(
        appContext.filesDir,
        "mathrec/${Pix2TextModel.DIRECTORY}"
    )

    fun file(name: String): File = File(directory, name)

    fun isInstalled(): Boolean = Pix2TextModel.files.all { model ->
        val file = file(model.name)
        file.isFile && file.length() == model.bytes
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("Could not delete the recognition model")
        }
    }

    suspend fun download(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = withContext(Dispatchers.IO) {
        if (isInstalled()) {
            onProgress(Pix2TextModel.totalBytes, Pix2TextModel.totalBytes)
            return@withContext
        }
        directory.mkdirs()
        if (!directory.isDirectory) {
            throw IOException("Could not create the recognition model directory")
        }

        var downloaded = 0L
        Pix2TextModel.files.forEach { model ->
            val target = file(model.name)
            val partial = File(directory, "${model.name}.part")
            if (partial.exists()) partial.delete()

            val connection = (
                URL(Pix2TextModel.BASE_URL + model.name).openConnection()
                    as HttpURLConnection
                ).apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "mnote/0.10 (+https://github.com/tkleisas/mnote)")
                setRequestProperty("Accept", "application/octet-stream")
            }

            try {
                val response = connection.responseCode
                if (response !in 200..299) {
                    throw IOException("Model download failed with HTTP $response")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                connection.inputStream.use { input ->
                    FileOutputStream(partial).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            onProgress(
                                downloaded.coerceAtMost(Pix2TextModel.totalBytes),
                                Pix2TextModel.totalBytes
                            )
                        }
                    }
                }
                if (partial.length() != model.bytes) {
                    throw IOException("Downloaded ${model.name} has the wrong size")
                }
                val actualHash = digest.digest().joinToString("") { byte ->
                    "%02x".format(byte)
                }
                if (!actualHash.equals(model.sha256, ignoreCase = true)) {
                    throw IOException("Downloaded ${model.name} failed its checksum")
                }
                if (target.exists()) target.delete()
                if (!partial.renameTo(target)) {
                    throw IOException("Could not store ${model.name}")
                }
            } finally {
                connection.disconnect()
                if (partial.exists() && (!target.exists() || target.length() != model.bytes)) {
                    partial.delete()
                }
            }
        }
        onProgress(Pix2TextModel.totalBytes, Pix2TextModel.totalBytes)
    }
}
