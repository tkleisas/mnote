package dev.mnote.app.ui.editor.image

import android.graphics.Bitmap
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageBlockLayerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val image = ImageBlock(
        id = ItemId("image-1"),
        z = 0,
        x = 80f,
        y = 100f,
        width = 100f,
        height = 40f,
        png = solidPng(Color.Green),
        createdAt = Instant.EPOCH
    )

    @Test
    fun draggingAnImageMovesItInPagePoints() {
        var movedX = -1f
        var movedY = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(
                        onMove = { _, x, y ->
                            movedX = x
                            movedY = y
                        }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performTouchInput {
            swipeRight()
        }

        composeTestRule.runOnIdle {
            assertTrue(movedX > image.x)
            assertEquals(image.y, movedY, 1f)
        }
    }

    @Test
    fun resizeHandleRequestsANewSize() {
        var resizedWidth = -1f
        var resizedHeight = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(
                        onResize = { _, _, _, width, height ->
                            resizedWidth = width
                            resizedHeight = height
                        }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("image-resize-image-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle {
            assertTrue(resizedWidth > image.width)
            assertTrue(resizedHeight > image.height)
        }
    }

    @Test
    fun rotationHandleRequestsARotation() {
        var degrees = 0f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(
                        onRotate = { _, value -> degrees = value }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("image-rotate-image-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle {
            assertTrue(degrees > 0f)
        }
    }

    @Test
    fun tappingAGroupedImageSelectsTheGroup() {
        var groupId: String? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(),
                    interactive = true,
                    groupIds = mapOf(image.id to "group-1"),
                    onGroupTap = { groupId = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals("group-1", groupId) }
        composeTestRule.onNodeWithTag("image-resize-image-1").assertDoesNotExist()
    }

    @Test
    fun resetControlClearsRotation() {
        var degrees = -1f
        val rotated = image.copy(rotationDegrees = 30f)
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(rotated),
                    pageScale = 1f,
                    actions = ImageBlockActions(
                        onRotate = { _, value -> degrees = value }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("image-reset-rotation-image-1").performClick()

        composeTestRule.runOnIdle {
            assertEquals(0f, degrees)
        }
    }

    @Test
    fun deleteControlRemovesTheImage() {
        var deleted: ImageBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(onDelete = { deleted = it }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("image-delete-image-1").performClick()

        composeTestRule.runOnIdle {
            assertEquals(image.id, deleted?.id)
        }
    }

    @Test
    fun moveModeDoesNotShowSelectionHandles() {
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(),
                    interactive = true,
                    interaction = ImageBlockInteraction.MOVE
                )
            }
        }

        composeTestRule.onNodeWithTag("image-content-image-1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("image-resize-image-1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("image-rotate-image-1").assertDoesNotExist()
    }

    @Test
    fun dragPreviewIsDrawnWhenCachedContentIsSuppressed() {
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.Red)
                    .testTag("image-preview")
            ) {
                ImageBlockLayer(
                    images = listOf(image),
                    pageScale = 1f,
                    actions = ImageBlockActions(),
                    interactive = true,
                    drawContent = false
                )
            }
        }

        val node = composeTestRule.onNodeWithTag("image-content-image-1")
        node.performTouchInput {
            down(center)
            moveBy(Offset(20f, 0f))
        }
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule
            .onNodeWithTag("image-preview")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "The dragged image preview must draw above cached content",
                Color.Red.toArgb(),
                bitmap.getPixel(130, 120)
            )
        } finally {
            bitmap.recycle()
        }
        node.performTouchInput { up() }
    }

    private fun solidPng(color: Color): ByteArray {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(color.toArgb())
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
