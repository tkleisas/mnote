package dev.mnote.app.ui.editor

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageNavigatorTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun middlePageButtonsInvokeTheirActions() {
        var previous = 0
        var next = 0
        var add = 0
        composeTestRule.setContent {
            PageNavigator(
                currentIndex = 1,
                pageCount = 3,
                onPrevious = { previous++ },
                onNext = { next++ },
                onAdd = { add++ }
            )
        }

        composeTestRule.onNodeWithTag("page-previous").performClick()
        composeTestRule.onNodeWithTag("page-next").performClick()
        composeTestRule.onNodeWithTag("page-add").performClick()

        composeTestRule.runOnIdle {
            assertEquals(1, previous)
            assertEquals(1, next)
            assertEquals(1, add)
        }
    }

    @Test
    fun firstPageDisablesPreviousAndLastPageDisablesNext() {
        composeTestRule.setContent {
            PageNavigator(
                currentIndex = 0,
                pageCount = 1,
                onPrevious = {},
                onNext = {},
                onAdd = {}
            )
        }

        composeTestRule.onNodeWithTag("page-previous").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("page-next").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("page-add").performClick()
    }
}
