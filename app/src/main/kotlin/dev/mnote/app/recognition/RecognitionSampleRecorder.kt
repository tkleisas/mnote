package dev.mnote.app.recognition

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Debug-only, opt-in capture of formula attempts for regression tests and
 * future model evaluation. Samples stay in app-private storage and are only
 * exported when the user explicitly chooses a destination.
 */
class RecognitionSampleRecorder(context: Context, rootOverride: File? = null) {
    private val appContext = context.applicationContext
    private val root = rootOverride ?: File(appContext.filesDir, "recognition-samples")
    private val metadata = File(root, "samples.jsonl")
    private val enabledFile = File(root, ENABLED_FILE)

    fun isEnabled(): Boolean = enabledFile.isFile

    fun setEnabled(enabled: Boolean) {
        if (enabled) {
            root.mkdirs()
            enabledFile.writeText("1")
        } else {
            enabledFile.delete()
        }
    }

    fun hasSamples(): Boolean = root.listFiles().orEmpty().any { it.extension == "png" }

    fun recordCandidate(bitmap: Bitmap, predictedLatex: String): String? {
        if (!isEnabled()) return null
        return runCatching {
            root.mkdirs()
            val id = UUID.randomUUID().toString()
            val image = File(root, "$id.png")
            image.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)) {
                    "Could not encode recognition sample"
                }
            }
            appendEvent(
                JSONObject()
                    .put("id", id)
                    .put("type", "candidate")
                    .put("predicted", predictedLatex)
                    .put("appVersion", appVersion())
            )
            id
        }.getOrNull()
    }

    fun recordDecision(sampleId: String?, approved: Boolean, latex: String?) {
        if (sampleId == null || !isEnabled()) return
        runCatching {
            appendEvent(
                JSONObject()
                    .put("id", sampleId)
                    .put("type", "decision")
                    .put("approved", approved)
                    .put("latex", latex)
            )
        }
    }

    fun clear() {
        root.deleteRecursively()
    }

    suspend fun export(destination: Uri) = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val output = resolver.openOutputStream(destination)
            ?: throw IOException("Could not open the sample export destination")
        output.use { stream ->
            ZipOutputStream(stream).use { zip ->
                zip.putNextEntry(ZipEntry(README_ENTRY))
                zip.write(README.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                root.listFiles().orEmpty()
                    .filter { it.isFile && it.name != ENABLED_FILE }
                    .forEach { file ->
                        zip.putNextEntry(ZipEntry(file.name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }
    }

    private fun appendEvent(event: JSONObject) {
        metadata.appendText(event.toString() + "\n")
    }

    private fun appVersion(): String = runCatching {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
    }.getOrDefault("?")

    private companion object {
        const val ENABLED_FILE = ".enabled"
        const val PNG_QUALITY = 100
        const val README_ENTRY = "README.txt"
        const val README = "mnote recognition samples\n\n" +
            "candidate lines describe the predicted LaTeX; decision lines record " +
            "whether the user approved the ghost and the final LaTeX. PNG files " +
            "are ink-only candidate images. These samples were captured only with " +
            "the debug capture toggle enabled.\n"
    }
}
