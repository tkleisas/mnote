package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathBlockLayerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val block = MathBlock(
        id = ItemId("math-1"),
        z = 0,
        x = 0f,
        y = 0f,
        width = 100f,
        height = 40f,
        latex = "x^2",
        svg = """
            <svg width="100" height="40">
              <path d="M0,0 L100,0 L100,40 L0,40 Z" fill="#000000"/>
            </svg>
        """.trimIndent(),
        svgWidth = 100f,
        svgHeight = 40f,
        createdAt = Instant.EPOCH
    )

    @Test
    fun tappingABlockRequestsAnEdit() {
        var edited: MathBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(onEdit = { edited = it }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performClick()

        composeTestRule.runOnIdle {
            assertEquals(block.id, edited?.id)
        }
    }

    @Test
    fun draggingABlockMovesItInPagePoints() {
        var movedX = -1f
        var movedY = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(
                        onMove = { _, x, y ->
                            movedX = x
                            movedY = y
                        }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performTouchInput {
            swipeRight()
        }

        composeTestRule.runOnIdle {
            assertTrue(movedX > block.x)
            assertEquals(block.y, movedY, 1f)
        }
    }

    @Test
    fun nonInteractiveLayerIgnoresTaps() {
        var edits = 0
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(onEdit = { edits++ }),
                    interactive = false
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performClick()

        composeTestRule.runOnIdle {
            assertEquals(0, edits)
        }
    }
}
