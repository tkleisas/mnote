package dev.mnote.app.ui.editor.math

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.model.BrushFamilyId
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathBlockDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun visualEditorShowsPreviewPanelAndPalette() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-editor-preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("math-editor-panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("math-palette").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Fraction").assertExists()
    }

    @Test
    fun plotActionIsAvailableForAnEditedFormula() {
        var plotted = false
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {},
                onPlot = { plotted = true }
            )
        }

        composeTestRule.onNodeWithTag("math-plot").performScrollTo().performClick()
        composeTestRule.runOnIdle { assert(plotted) }
    }

    @Test
    fun deleteWithSourceActionIsExposedForDerivedFormulas() {
        var deletedWithSource = false
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {},
                onDeleteWithSource = { deletedWithSource = true }
            )
        }

        composeTestRule.onNodeWithTag("math-delete-with-source").performScrollTo().performClick()
        composeTestRule.runOnIdle { assert(deletedWithSource) }
    }

    @Test
    fun reRecognizeActionRecognizesSourceInkAndConfirmsEditedDraft() {
        var recognized = 0
        var captured: MathBlockDraft? = null
        var regularConfirm = false
        val service = object : MathRecognitionService {
            override fun isModelInstalled(): Boolean = true

            override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

            override suspend fun recognize(bitmap: Bitmap): String {
                recognized++
                return "y+2"
            }
        }
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = service,
                onConfirm = { regularConfirm = true },
                onDelete = {},
                onDismiss = {},
                sourceStrokes = listOf(sourceStroke()),
                onConfirmReRecognized = { captured = it }
            )
        }

        composeTestRule.onNodeWithTag("math-re-recognize").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) {
            runCatching {
                composeTestRule.onNodeWithTag("math-input").assertTextEquals("y+2")
            }.isSuccess
        }
        composeTestRule.onNodeWithTag("math-confirm").performClick()
        composeTestRule.waitUntil(5_000) { captured != null }
        composeTestRule.runOnIdle {
            assertEquals(1, recognized)
            assertEquals("y+2", captured?.latex)
            assertEquals(false, regularConfirm)
        }
    }

    @Test
    fun reRecognizeActionIsOnlyShownForDerivedFormulas() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-re-recognize").assertDoesNotExist()
    }

    @Test
    fun kernelOperationButtonsInvokeSelectedOperation() {
        var selected: KernelOperation? = null
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {},
                kernelOperations = listOf(KernelOperation.SIMPLIFY, KernelOperation.SOLVE),
                onKernelOperation = { selected = it }
            )
        }

        composeTestRule.onNodeWithTag("math-kernel-simplify").performClick()
        composeTestRule.runOnIdle { assertEquals(KernelOperation.SIMPLIFY, selected) }
    }

    @Test
    fun kernelPlotOperationButtonInvokesPlotAction() {
        var selected: KernelOperation? = null
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {},
                kernelOperations = listOf(KernelOperation.PLOT_2D),
                onKernelOperation = { selected = it }
            )
        }

        composeTestRule.onNodeWithTag("math-kernel-plot_2d").performClick()
        composeTestRule.runOnIdle { assertEquals(KernelOperation.PLOT_2D, selected) }
    }

    @Test
    fun staleKernelResultShowsRecomputeAction() {
        var recomputed = false
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "2x",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {},
                isKernelResultStale = true,
                onRecomputeResult = { recomputed = true }
            )
        }

        composeTestRule.onNodeWithTag("math-recompute-result").performClick()
        composeTestRule.runOnIdle { assert(recomputed) }
    }

    @Test
    fun paletteInsertionReachesTheHiddenMathInput() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithContentDescription("Fraction").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-input")
            .assertTextEquals("\\frac{}{}")
    }

    @Test
    fun numberRowInsertsDigitsAndSignsWithoutTheKeyboard() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-number-1").performClick()
        composeTestRule.onNodeWithTag("math-number-2").performClick()
        composeTestRule.onNodeWithTag("math-number-decimal-point").performClick()
        composeTestRule.onNodeWithTag("math-number-5").performClick()
        composeTestRule.onNodeWithTag("math-number-minus").performClick()
        composeTestRule.onNodeWithTag("math-number-3").performClick()
        composeTestRule.onNodeWithTag("math-number-decimal-comma").performClick()
        composeTestRule.onNodeWithTag("math-number-4").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-input").assertTextEquals("12.5-3,4")
    }

    @Test
    fun variableRowInsertsCommonVariablesWithoutTheKeyboard() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-variable-x").performClick()
        composeTestRule.onNodeWithTag("math-variable-y").performClick()
        composeTestRule.onNodeWithTag("math-variable-a").performClick()
        composeTestRule.onNodeWithTag("math-variable-b").performClick()
        composeTestRule.onNodeWithTag("math-variable-n").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-input").assertTextEquals("xyabn")
    }

    @Test
    fun operatorKeysInsertExpressionsWithoutTheKeyboard() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-variable-x").performClick()
        composeTestRule.onNodeWithTag("math-operator-plus").performClick()
        composeTestRule.onNodeWithTag("math-variable-y").performClick()
        composeTestRule.onNodeWithTag("math-operator-equals").performClick()
        composeTestRule.onNodeWithTag("math-operator-open-paren").performClick()
        composeTestRule.onNodeWithTag("math-variable-a").performClick()
        composeTestRule.onNodeWithTag("math-operator-close-paren").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-input").assertTextEquals("x+y=(a)")
    }

    @Test
    fun unparsableInitialFormulaOpensInLatexMode() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "\\frac{",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = null,
                onDismiss = {}
            )
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-palette").assertDoesNotExist()
        composeTestRule.onNodeWithTag("math-mode-latex").assertIsDisplayed()
    }

    @Test
    fun modeToggleShowsTheLatexSourceEditor() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "x^2",
                editing = true,
                initialMode = MathEditorMode.VISUAL,
                recognitionService = FakeRecognitionService,
                onConfirm = {},
                onDelete = {},
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("math-mode-latex").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("math-mode-latex").assertIsDisplayed()
        composeTestRule.onNodeWithTag("math-palette").assertDoesNotExist()
    }
}

private fun sourceStroke(): InkStroke {
    val batch = MutableStrokeInputBatch()
    listOf(
        20f to 20f,
        60f to 20f,
        40f to 50f,
        80f to 50f
    ).forEachIndexed { index, (x, y) ->
        batch.add(InputToolType.STYLUS, x, y, index.toLong())
    }
    val bytes = ByteArrayOutputStream().use { output ->
        batch.encode(output)
        output.toByteArray()
    }
    return InkStroke(
        id = ItemId("source-ink"),
        z = 0,
        input = bytes,
        brush = BrushSpec(sizePt = 4f, family = BrushFamilyId.PRESSURE_PEN),
        createdAt = Instant.EPOCH
    )
}

private object FakeRecognitionService : MathRecognitionService {
    override fun isModelInstalled(): Boolean = false

    override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

    override suspend fun recognize(bitmap: Bitmap): String = ""
}
