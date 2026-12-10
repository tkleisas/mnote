package dev.mnote.app.ui.editor.formula

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.ui.editor.EditorViewModel
import dev.mnote.core.data.SqlDelightNotebookRepository
import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.UuidIdGenerator
import java.io.ByteArrayOutputStream
import java.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FormulaAssistPipelineTest {
    @Test
    fun savedPenStrokesBecomeARecognizableCandidate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val driver = AndroidSqliteDriver(
            schema = MnoteDatabase.Schema,
            context = context,
            name = null
        )
        val repository = SqlDelightNotebookRepository(
            database = MnoteDatabase(driver),
            idGenerator = UuidIdGenerator(),
            clock = Clock.systemUTC()
        )
        try {
            val created = repository.createNotebook(
                "Formula pipeline",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val viewModel = EditorViewModel(
                notebookId = created.notebook.id,
                repository = repository,
                recognitionService = FakeRecognitionService
            )
            withTimeout(2_000) {
                viewModel.state.first { !it.isLoading && it.page != null }
            }
            viewModel.setFormulaAssistEnabled(true)

            viewModel.saveStrokes(listOf(stroke()))

            val candidate = withTimeout(3_000) {
                viewModel.formulaCandidates.first()
            }
            assertEquals(created.firstPage.id, candidate.pageId)
            assertEquals(1, candidate.strokeIds.size)
            assertTrue(candidate.bounds.width > 20f)
            assertTrue(candidate.bounds.height > 20f)

            val bitmap = requireNotNull(
                FormulaCandidateRasterizer.render(
                    requireNotNull(viewModel.state.value.page),
                    candidate
                )
            )
            try {
                assertTrue(bitmap.width > 0 && bitmap.height > 0)
                var hasInk = false
                for (y in 0 until bitmap.height step 4) {
                    for (x in 0 until bitmap.width step 4) {
                        if (bitmap.getPixel(x, y) != Color.WHITE) {
                            hasInk = true
                            break
                        }
                    }
                    if (hasInk) break
                }
                assertTrue("The rasterizer should draw the candidate ink", hasInk)
            } finally {
                bitmap.recycle()
            }
            viewModel.dismissFormulaGhost()
        } finally {
            driver.close()
        }
    }

    private fun stroke(): NewInkStroke {
        val batch = MutableStrokeInputBatch()
        listOf(
            40f to 60f,
            70f to 90f,
            100f to 60f,
            130f to 90f
        ).forEachIndexed { index, (x, y) ->
            batch.add(InputToolType.STYLUS, x, y, index.toLong())
        }
        return NewInkStroke(
            input = ByteArrayOutputStream().use { output ->
                batch.encode(output)
                output.toByteArray()
            },
            brush = dev.mnote.core.model.BrushSpec(
                sizePt = 4f,
                family = dev.mnote.core.model.BrushFamilyId.PRESSURE_PEN
            )
        )
    }

    private object FakeRecognitionService : MathRecognitionService {
        override fun isModelInstalled(): Boolean = true

        override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

        override suspend fun recognize(bitmap: Bitmap): String = "x+1"
    }
}
