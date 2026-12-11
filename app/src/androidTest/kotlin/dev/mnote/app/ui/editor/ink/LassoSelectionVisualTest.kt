package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LassoSelectionVisualTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun selectedStrokesReceiveAVisibleSelectionTreatment() {
        val stroke = requireNotNull(inkStroke().toInkStroke())
        val selection = LassoSelection(
            indices = setOf(0),
            bounds = PageBounds(0f, 0f, 200f, 100f)
        )

        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf(stroke) },
                    selectableCount = 1,
                    state = LassoState(selection = selection),
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onMove = { _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = {}
                    )
                )
            }
        }
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule
            .onNodeWithTag("lasso")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "Selection bounds should be tinted so the selection is obvious",
                Color.White.toArgb(),
                bitmap.getPixel(100, 80)
            )
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun lassoFormulaActionPassesSelectedIndices() {
        val stroke = requireNotNull(inkStroke().toInkStroke())
        var selected: Set<Int>? = null
        composeTestRule.setContent {
            Box(modifier = Modifier.size(200.dp)) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf(stroke) },
                    selectableCount = 1,
                    state = LassoState(
                        selection = LassoSelection(
                            indices = setOf(0),
                            bounds = PageBounds(0f, 0f, 200f, 100f)
                        )
                    ),
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onMove = { _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = { selected = it },
                        onDelete = {}
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-recognize-formula").performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf(0), selected)
        }
    }

    @Test
    fun lassoRotationHandlePreviewsAndCommitsASelectionRotation() {
        val stroke = requireNotNull(inkStroke().toInkStroke())
        val selection = LassoSelection(
            indices = setOf(0),
            bounds = PageBounds(20f, 600f, 180f, 680f)
        )
        val state = mutableStateOf(LassoState(selection = selection))
        var committedDegrees = 0f
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(width = 600.dp, height = 400.dp)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf(stroke) },
                    selectableCount = 1,
                    state = state.value,
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onRotationChange = { degrees ->
                            state.value = state.value.copy(rotationDegrees = degrees)
                        },
                        onMove = { _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = {},
                        onRotate = { _, degrees ->
                            committedDegrees = degrees
                            state.value = LassoState()
                        }
                    )
                )
            }
        }

        val marginPx = with(composeTestRule.density) { 28.dp.toPx() }
        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(100f, 600f - marginPx))
            moveBy(Offset(60f, 0f))
        }
        composeTestRule.waitForIdle()
        assertTrue(
            "Rotation must preview while the pointer is down",
            state.value.rotationDegrees > 0f
        )

        composeTestRule.onNodeWithTag("lasso").performTouchInput { up() }
        composeTestRule.runOnIdle {
            assertTrue(
                "Releasing the pointer must commit the rotation",
                committedDegrees > 0f
            )
        }
    }

    @Test
    fun lassoMathSelectionOffersDelete() {
        var deleted: Set<dev.mnote.core.model.ItemId> = emptySet()
        val math = dev.mnote.core.model.MathBlock(
            id = dev.mnote.core.model.ItemId("math-1"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 100f,
            height = 40f,
            latex = "x+1",
            svg = "<svg width=\"100\" height=\"40\"></svg>",
            svgWidth = 100f,
            svgHeight = 40f,
            createdAt = Instant.EPOCH
        )
        composeTestRule.setContent {
            Box(modifier = Modifier.size(200.dp)) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    mathBlocks = listOf(math),
                    state = LassoState(
                        selection = LassoSelection(
                            indices = emptySet(),
                            bounds = PageBounds(20f, 20f, 120f, 60f),
                            mathIds = setOf(math.id)
                        )
                    ),
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onMove = { _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = {},
                        onDeleteMath = { deleted = it }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-delete-math").performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf(math.id), deleted)
        }
    }

    private fun inkStroke(): InkStroke {
        val batch = MutableStrokeInputBatch()
        listOf(20f, 60f, 100f, 140f, 180f).forEachIndexed { index, x ->
            batch.add(InputToolType.STYLUS, x, 20f, index.toLong())
        }
        val output = ByteArrayOutputStream()
        batch.encode(output)
        return InkStroke(
            id = ItemId("selected"),
            z = 0,
            input = output.toByteArray(),
            brush = BrushSpec(
                colorArgb = Color.Black.toArgb(),
                sizePt = 12f,
                epsilon = 0.1f
            ),
            createdAt = Instant.EPOCH
        )
    }
}
