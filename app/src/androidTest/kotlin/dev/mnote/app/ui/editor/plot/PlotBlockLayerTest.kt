package dev.mnote.app.ui.editor.plot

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
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlotBlockLayerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val plot = PlotBlock(
        id = ItemId("plot-1"),
        z = 0,
        x = 80f,
        y = 100f,
        width = 100f,
        height = 60f,
        spec = PlotSpec.Curve2D(
            expressionLatex = "x",
            xMin = 0.0,
            xMax = 1.0,
            series = listOf(
                PlotCurve2D(
                    label = "x",
                    points = listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0)),
                    style = PlotSeriesStyle(colorArgb = Color.Red.toArgb(), widthPt = 3f)
                )
            )
        ),
        style = PlotStyle(),
        createdAt = Instant.EPOCH
    )

    @Test
    fun draggingAPlotMovesItInPagePoints() {
        var movedX = -1f
        var movedY = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(onMove = { _, x, y ->
                        movedX = x
                        movedY = y
                    }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performTouchInput { swipeRight() }

        composeTestRule.runOnIdle {
            assertTrue(movedX > plot.x)
            assertEquals(plot.y, movedY, 1f)
        }
    }

    @Test
    fun resizeHandleRequestsANewSize() {
        var resizedWidth = -1f
        var resizedHeight = -1f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(onResize = { _, _, _, width, height ->
                        resizedWidth = width
                        resizedHeight = height
                    }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plot-resize-plot-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle {
            assertTrue(resizedWidth > plot.width)
            assertTrue(resizedHeight > plot.height)
        }
    }

    @Test
    fun rotationHandleRequestsARotation() {
        var degrees = 0f
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(onRotate = { _, value -> degrees = value }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plot-rotate-plot-1").performTouchInput {
            swipe(center, center + Offset(40f, 0f))
        }

        composeTestRule.runOnIdle { assertTrue(degrees > 0f) }
    }

    @Test
    fun resetRotationAndDeleteControlsWork() {
        var degrees = -1f
        var deleted: PlotBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot.copy(rotationDegrees = 30f)),
                    pageScale = 1f,
                    actions = PlotBlockActions(
                        onRotate = { _, value -> degrees = value },
                        onDelete = { deleted = it }
                    ),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plot-reset-rotation-plot-1").performClick()
        assertEquals(0f, degrees)
        composeTestRule.onNodeWithTag("plot-delete-plot-1").performClick()
        composeTestRule.runOnIdle { assertEquals(plot.id, deleted?.id) }
    }

    @Test
    fun duplicateControlRequestsAPlotCopy() {
        var duplicated: PlotBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(onDuplicate = { duplicated = it }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plot-duplicate-plot-1").performClick()
        composeTestRule.runOnIdle { assertEquals(plot.id, duplicated?.id) }
    }

    @Test
    fun styleControlRequestsThePlotStyleEditor() {
        var styled: PlotBlock? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(onEditStyle = { styled = it }),
                    interactive = true
                )
            }
        }

        composeTestRule.onNodeWithTag("plot-content-plot-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plot-style-plot-1").performClick()
        composeTestRule.runOnIdle { assertEquals(plot.id, styled?.id) }
    }

    @Test
    fun dragPreviewIsDrawnWhenCachedContentIsSuppressed() {
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.White)
                    .testTag("plot-preview")
            ) {
                PlotBlockLayer(
                    plots = listOf(plot),
                    pageScale = 1f,
                    actions = PlotBlockActions(),
                    interactive = true,
                    drawContent = false
                )
            }
        }

        val node = composeTestRule.onNodeWithTag("plot-content-plot-1")
        node.performTouchInput {
            down(center)
            moveBy(Offset(20f, 0f))
        }
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onNodeWithTag("plot-preview")
            .captureToImage()
            .asAndroidBitmap()
        try {
            var changed = false
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    if (bitmap.getPixel(x, y) != Color.White.toArgb()) {
                        changed = true
                        break
                    }
                }
                if (changed) break
            }
            assertTrue("The dragged plot preview must draw above cached content", changed)
        } finally {
            bitmap.recycle()
        }
        node.performTouchInput { up() }
    }
}
