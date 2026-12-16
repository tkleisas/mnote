package dev.mnote.app.ui.editor.formula

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.mnote.core.model.PageId
import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FormulaGhostOverlayTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun approveAndDismissControlsInvokeActions() {
        var approved = false
        var dismissed = false
        var edited = false
        val ghost = FormulaGhost(
            candidateId = 1,
            pageId = PageId("page"),
            strokeIds = emptySet(),
            bounds = FormulaBounds(40f, 40f, 180f, 100f),
            latex = "x+1",
            svg = "<svg width=\"100\" height=\"40\"><rect width=\"100\" height=\"40\" fill=\"#000\"/></svg>",
            svgWidth = 100f,
            svgHeight = 40f,
            x = 50f,
            y = 50f,
            width = 100f,
            height = 40f
        )

        composeTestRule.setContent {
            Box(modifier = Modifier.size(400.dp)) {
                FormulaGhostOverlay(
                    ghost = ghost,
                    pageScale = 1f,
                    actions = FormulaGhostActions(
                        onApprove = { approved = true },
                        onDismiss = { dismissed = true },
                        onEdit = { edited = true }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("formula-ghost-edit").performClick()
        composeTestRule.onNodeWithText("✓").performClick()
        composeTestRule.onNodeWithText("✕").performClick()
        composeTestRule.runOnIdle {
            assertTrue(edited)
            assertTrue(approved)
            assertTrue(dismissed)
        }
    }
}
