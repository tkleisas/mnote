package dev.mnote.app.ui.editor

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.mnote.app.R
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.ui.theme.MnoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotebookChipTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun compactChipExpandsAndOpensSpeakerNotes() {
        var notesOpened = 0

        composeTestRule.setContent {
            MnoteTheme {
                NotebookChip(
                    title = "Calculus",
                    mode = NotebookChipMode.COMPACT,
                    actions = NotebookChipActions(
                        onBack = {},
                        onPages = {},
                        onNotes = { notesOpened++ },
                        onPresent = {},
                        onExport = {},
                        onFocus = {}
                    )
                )
            }
        }

        composeTestRule.onNodeWithText("Calculus").assertExists()
        composeTestRule
            .onNodeWithContentDescription(context.getString(R.string.notebook_menu))
            .performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.notes)).performClick()

        composeTestRule.runOnIdle {
            assertEquals(1, notesOpened)
        }
    }

    @Test
    fun expandedChipExposesActionsImmediately() {
        composeTestRule.setContent {
            MnoteTheme {
                NotebookChip(
                    title = "Geometry",
                    mode = NotebookChipMode.EXPANDED,
                    actions = NotebookChipActions(
                        onBack = {},
                        onPages = {},
                        onNotes = {},
                        onPresent = {},
                        onExport = {},
                        onFocus = {}
                    )
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.pages_title)).assertExists()
        composeTestRule.onNodeWithText(context.getString(R.string.present)).assertExists()
        composeTestRule.onNodeWithText(context.getString(R.string.notes)).assertExists()
    }
}
