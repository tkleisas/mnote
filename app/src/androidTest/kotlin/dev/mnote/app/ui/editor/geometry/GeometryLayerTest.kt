package dev.mnote.app.ui.editor.geometry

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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.app.ui.editor.DrawingTool
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeometryLayerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f)

    private fun page(shapes: List<GeometryShape> = emptyList()) = Page(
        id = PageId("page"),
        notebookId = NotebookId("notebook"),
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.DOTTED,
        notes = "",
        inkStrokes = emptyList(),
        shapes = shapes
    )

    private fun line() = GeometryShape(
        id = ItemId("shape-1"),
        z = 0,
        kind = GeometryKind.LINE,
        points = listOf(ShapePoint(50f, 50f), ShapePoint(150f, 50f)),
        style = style,
        createdAt = Instant.EPOCH
    )

    private fun tool(tool: DrawingTool) = InkToolConfig(
        tool = tool,
        colorArgb = 0xFF000000.toInt(),
        sizePt = 2f
    )

    @Test
    fun draggingALineToolInsertsAShape() {
        var inserted: NewGeometryShape? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.LINE),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onInsert = { inserted = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            swipe(Offset(50f, 50f), Offset(200f, 100f), durationMillis = 300)
        }

        composeTestRule.runOnIdle {
            assertNotNull(inserted)
            assertEquals(GeometryKind.LINE, inserted?.kind)
            assertEquals(ShapePoint(50f, 50f), inserted?.points?.first())
            assertEquals(ShapePoint(200f, 100f), inserted?.points?.last())
        }
    }

    @Test
    fun tappingThePointToolInsertsAPoint() {
        var inserted: NewGeometryShape? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.POINT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onInsert = { inserted = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 100f))
        }

        composeTestRule.runOnIdle {
            assertNotNull(inserted)
            assertEquals(GeometryKind.POINT, inserted?.kind)
            assertEquals(ShapePoint(100f, 100f), inserted?.points?.single())
        }
    }

    @Test
    fun selectingAShapeAndTappingTheDeleteHandleDeletesIt() {
        var deleted: GeometryShape? = null
        val shape = line()
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.SELECT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onDelete = { deleted = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(150f, 50f))
        }

        composeTestRule.runOnIdle {
            assertEquals(shape.id, deleted?.id)
        }
    }

    @Test
    fun tappingALabelWithTheLabelToolRequestsAnEdit() {
        var edited: GeometryShape? = null
        val label = GeometryShape(
            id = ItemId("label-1"),
            z = 0,
            kind = GeometryKind.LABEL,
            points = listOf(ShapePoint(100f, 100f)),
            style = style,
            text = "A",
            createdAt = Instant.EPOCH
        )
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(label)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.LABEL),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onEditLabel = { edited = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 100f))
        }

        composeTestRule.runOnIdle {
            assertEquals(label.id, edited?.id)
        }
    }

    @Test
    fun editingAPointMovesALineEndpoint() {
        var updated: GeometryShape? = null
        val shape = line()
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.EDIT_POINTS),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onUpdate = { updated = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            swipe(Offset(50f, 50f), Offset(80f, 90f), durationMillis = 300)
        }

        composeTestRule.runOnIdle {
            val edited = requireNotNull(updated)
            assertEquals(80f, edited.points.first().x, 0.001f)
            assertEquals(90f, edited.points.first().y, 0.001f)
        }
    }

    @Test
    fun tappingTheDuplicateHandleRequestsACopy() {
        var duplicated: GeometryShape? = null
        val shape = line()
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.SELECT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onDuplicate = { duplicated = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(50f, 50f))
        }

        composeTestRule.runOnIdle {
            assertEquals(shape.id, duplicated?.id)
        }
    }

    @Test
    fun dragPreviewIsDrawnWhenCachedContentIsSuppressed() {
        val shape = line()
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.Red)
                    .testTag("geometry-preview")
            ) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.SELECT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions()
                    ),
                    drawContent = false
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            down(Offset(100f, 50f))
            moveBy(Offset(60f, 0f))
        }
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule
            .onNodeWithTag("geometry-preview")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "The dragged geometry preview must draw above cached content",
                Color.Red.toArgb(),
                bitmap.getPixel(160, 50)
            )
        } finally {
            bitmap.recycle()
        }
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput { up() }
    }

    @Test
    fun draggingTheRotationHandleRotatesAShape() {
        var updated: GeometryShape? = null
        val shape = line()
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.SELECT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onUpdate = { updated = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            swipe(Offset(100f, 78f), Offset(150f, 100f), durationMillis = 300)
        }

        composeTestRule.runOnIdle {
            val rotated = requireNotNull(updated)
            assertTrue(rotated.points.first() != shape.points.first())
        }
    }

    @Test
    fun draggingASelectedShapeRequestsAnUpdate() {
        var updated: GeometryShape? = null
        val shape = line()
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                GeometryLayer(
                    page = page(listOf(shape)),
                    pageScale = 1f,
                    options = GeometryLayerOptions(
                        toolConfig = tool(DrawingTool.SELECT),
                        snapEnabled = false,
                        fillShapes = false,
                        actions = GeometryActions(onUpdate = { updated = it })
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            click(Offset(100f, 50f))
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("geometry-layer").performTouchInput {
            swipe(Offset(100f, 50f), Offset(150f, 100f), durationMillis = 300)
        }

        composeTestRule.runOnIdle {
            assertNotNull(updated)
            assertTrue(updated!!.points.first().x > shape.points.first().x)
        }
    }
}
