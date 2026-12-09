package dev.mnote.app.recognition

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Pix2TextRecognizerTest {
    @Test
    fun recognizesPrintedAndHandwrittenFormulaImages() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val targetContext = instrumentation.targetContext
        val modelStore = Pix2TextModelStore(targetContext)
        assumeTrue("Recognition model files are not installed", modelStore.isInstalled())
        val tokenizer = ByteLevelTokenizer.fromAssets(targetContext)
        val recognizer = Pix2TextRecognizer(modelStore, tokenizer)

        val printed = instrumentation.context.assets.open("formula2.png").use { stream ->
            BitmapFactory.decodeStream(stream)
        }
        val printedLatex = kotlinx.coroutines.runBlocking {
            recognizer.recognize(printed)
        }
        printed.recycle()
        assertTrue(printedLatex, printedLatex.contains("\\frac"))

        val handwritten = instrumentation.context.assets.open("hw-formula1.png").use { stream ->
            BitmapFactory.decodeStream(stream)
        }
        val handwrittenLatex = kotlinx.coroutines.runBlocking {
            recognizer.recognize(handwritten)
        }
        handwritten.recycle()
        assertEquals(
            "S_{2}-S_{1}=\\int_{t_{1}}^{t_{2}}vdt",
            handwrittenLatex.replace(" ", "")
        )
    }
}
