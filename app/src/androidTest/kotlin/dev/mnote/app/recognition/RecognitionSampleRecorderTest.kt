package dev.mnote.app.recognition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecognitionSampleRecorderTest {
    @Test
    fun candidateAndDecisionAreRecordedAndExportable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.cacheDir, "recognition-samples-test")
        val export = File(context.cacheDir, "recognition-samples-test.zip")
        val recorder = RecognitionSampleRecorder(context, rootOverride = root)
        try {
            recorder.setEnabled(true)
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            val id = requireNotNull(recorder.recordCandidate(bitmap, "x+1"))
            bitmap.recycle()
            recorder.recordDecision(id, approved = true, latex = "x+1")
            assertTrue(recorder.hasSamples())

            recorder.export(Uri.fromFile(export))

            ZipFile(export).use { zip ->
                assertEquals(3, zip.size())
                assertTrue(zip.getEntry("$id.png") != null)
                assertTrue(zip.getEntry("samples.jsonl") != null)
            }
        } finally {
            recorder.clear()
            export.delete()
        }
    }
}
