package dev.mnote.app.ui.editor.math

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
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
    fun paletteInsertionReachesTheHiddenMathInput() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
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
    fun unparsableInitialFormulaOpensInLatexMode() {
        composeTestRule.setContent {
            MathBlockDialog(
                initialLatex = "\\frac{",
                editing = false,
                initialMode = MathEditorMode.VISUAL,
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
