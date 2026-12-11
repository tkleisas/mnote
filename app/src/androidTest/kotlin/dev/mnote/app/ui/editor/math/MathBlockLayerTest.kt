package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
        composeTestRule.waitForIdle()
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
    fun dragPreviewIsDrawnWhenCachedContentIsSuppressed() {
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.Red)
                    .testTag("math-preview")
            ) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(),
                    interactive = true,
                    drawContent = false
                )
            }
        }

        val node = composeTestRule.onNodeWithContentDescription("x^2")
        node.performTouchInput {
            down(center)
            moveBy(Offset(60f, 0f))
        }
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule
            .onNodeWithTag("math-preview")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "The dragged math preview must draw above cached content",
                Color.Red.toArgb(),
                bitmap.getPixel(80, 20)
            )
        } finally {
            bitmap.recycle()
        }
        node.performTouchInput { up() }
    }

    @Test
    fun deleteControlRemovesABlockWhenEnabled() {
        var deleted: MathBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(onDelete = { deleted = it }),
                    interactive = true,
                    drawContent = false,
                    showDelete = true
                )
            }
        }

        composeTestRule.onNodeWithTag("math-delete-math-1").performClick()

        composeTestRule.runOnIdle {
            assertEquals(block.id, deleted?.id)
        }
    }

    @Test
    fun moveModeDoesNotOpenTheEditor() {
        var edits = 0
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(onEdit = { edits++ }),
                    interactive = true,
                    interaction = MathBlockInteraction.MOVE
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performClick()

        composeTestRule.runOnIdle {
            assertEquals(0, edits)
        }
    }

    @Test
    fun resizeHandleRequestsANewSize() {
        var resizedWidth = -1f
        var resizedHeight = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(
                        onResize = { _, _, _, width, height ->
                            resizedWidth = width
                            resizedHeight = height
                        }
                    ),
                    interactive = true,
                    interaction = MathBlockInteraction.EDIT
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("math-resize-math-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle {
            assertTrue(resizedWidth > block.width)
            assertTrue(resizedHeight > block.height)
        }
    }

    @Test
    fun rotationHandleRequestsARotation() {
        var degrees = 0f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                MathBlockLayer(
                    blocks = listOf(block),
                    pageScale = 1f,
                    actions = MathBlockActions(
                        onRotate = { _, value -> degrees = value }
                    ),
                    interactive = true,
                    interaction = MathBlockInteraction.EDIT
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("x^2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("math-rotate-math-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle {
            assertTrue(degrees > 0f)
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
