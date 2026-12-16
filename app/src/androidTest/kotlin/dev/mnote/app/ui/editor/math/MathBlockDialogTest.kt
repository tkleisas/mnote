package dev.mnote.app.ui.editor.math

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.settings.MathEditorMode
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

        composeTestRule.onNodeWithTag("math-plot").performClick()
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

        composeTestRule.onNodeWithTag("math-delete-with-source").performClick()
        composeTestRule.runOnIdle { assert(deletedWithSource) }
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

private object FakeRecognitionService : MathRecognitionService {
    override fun isModelInstalled(): Boolean = false

    override suspend fun downloadModel(onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit) = Unit

    override suspend fun recognize(bitmap: Bitmap): String = ""
}
