package dev.mnote.app.ui.editor

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.mnote.app.R
import dev.mnote.app.ui.theme.MnoteTheme
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageManagerDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun page(id: String, position: Int) = PageSummary(PageId(id), position)

    @Test
    fun lastPageCannotBeDeletedAndCanStillBeDuplicated() {
        var duplicates = 0
        var deletes = 0
        val onlyPage = page("page-1", 0)

        composeTestRule.setContent {
            MnoteTheme {
                PageManagerDialog(
                    pages = listOf(onlyPage),
                    currentPageId = onlyPage.id,
                    thumbnails = emptyMap(),
                    actions = PageManagerActions(
                        onSelect = {},
                        onMove = { _, _ -> },
                        onAdd = {},
                        onDuplicate = { duplicates++ },
                        onDelete = { deletes++ },
                        onDismiss = {}
                    )
                )
            }
        }

        composeTestRule.onAllNodesWithText("⋮")[0].performClick()
        composeTestRule
            .onNodeWithText(context.getString(R.string.delete_page))
            .assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.duplicate_page)).performClick()

        composeTestRule.runOnIdle {
            assertEquals(1, duplicates)
            assertEquals(0, deletes)
        }
    }

    @Test
    fun deleteIsAvailableWhenAnotherPageRemains() {
        var deleted: PageId? = null
        val first = page("page-1", 0)
        val second = page("page-2", 1)

        composeTestRule.setContent {
            MnoteTheme {
                PageManagerDialog(
                    pages = listOf(first, second),
                    currentPageId = first.id,
                    thumbnails = emptyMap(),
                    actions = PageManagerActions(
                        onSelect = {},
                        onMove = { _, _ -> },
                        onAdd = {},
                        onDuplicate = {},
                        onDelete = { deleted = it },
                        onDismiss = {}
                    )
                )
            }
        }

        composeTestRule.onAllNodesWithText("⋮")[0].performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.delete_page)).performClick()

        composeTestRule.runOnIdle {
            assertEquals(first.id, deleted)
        }
    }
}
