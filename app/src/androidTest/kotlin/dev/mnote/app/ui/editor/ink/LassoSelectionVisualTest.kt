package dev.mnote.app.ui.editor.ink

import android.graphics.Bitmap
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.ShapePoint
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
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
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
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = { selected = it },
                        onDelete = { _ -> }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-recognize-formula").performScrollTo().performClick()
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
                        onTransform = { _, _, _, degrees ->
                            committedDegrees = degrees
                            state.value = LassoState()
                        },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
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
    fun lassoImageSelectionPreviewsAndCommitsRotation() {
        val image = ImageBlock(
            id = ItemId("rotate-image"),
            z = 0,
            x = 20f,
            y = 600f,
            width = 160f,
            height = 80f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(20f, 600f, 180f, 680f),
            imageIds = setOf(image.id)
        )
        val state = mutableStateOf(LassoState(selection = selection))
        var committed: LassoSelection? = null
        var degrees = 0f
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(width = 600.dp, height = 400.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(image),
                    state = state.value,
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onRotationChange = { state.value = state.value.copy(rotationDegrees = it) },
                        onTransform = { selected, _, _, rotation ->
                            committed = selected
                            degrees = rotation
                            state.value = LassoState()
                        },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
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
        assertTrue(state.value.rotationDegrees > 0f)

        composeTestRule.onNodeWithTag("lasso").performTouchInput { up() }
        composeTestRule.runOnIdle {
            assertEquals(setOf(image.id), committed?.imageIds)
            assertTrue(degrees > 0f)
        }
    }

    @Test
    fun lassoSelectsImagesAndShapes() {
        var selected: LassoSelection? = null
        val image = ImageBlock(
            id = ItemId("lasso-image"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 60f,
            height = 60f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val shape = GeometryShape(
            id = ItemId("lasso-shape"),
            z = 1,
            kind = GeometryKind.RECTANGLE,
            points = listOf(ShapePoint(120f, 20f), ShapePoint(180f, 80f)),
            style = GeometryStyle(
                strokeColorArgb = Color.Black.toArgb(),
                strokeWidthPt = 2f
            ),
            createdAt = Instant.EPOCH
        )
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(image),
                    shapes = listOf(shape),
                    state = LassoState(),
                    actions = LassoActions(
                        onSelectionChange = { selected = it },
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(10f, 10f))
            moveTo(Offset(200f, 10f))
            moveTo(Offset(200f, 100f))
            moveTo(Offset(10f, 100f))
            up()
        }
        composeTestRule.runOnIdle {
            assertEquals(setOf(image.id), selected?.imageIds)
            assertEquals(setOf(shape.id), selected?.shapeIds)
        }
    }

    private fun solidPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(android.graphics.Color.GREEN)
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun lassoSelectsAllMembersOfAGroup() {
        var selected: LassoSelection? = null
        val first = ImageBlock(
            id = ItemId("grouped-image-1"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val second = ImageBlock(
            id = ItemId("grouped-image-2"),
            z = 1,
            x = 100f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(first, second),
                    groupIds = mapOf(
                        first.id to "group-1",
                        second.id to "group-1"
                    ),
                    state = LassoState(),
                    actions = LassoActions(
                        onSelectionChange = { selected = it },
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(10f, 10f))
            moveTo(Offset(70f, 10f))
            moveTo(Offset(70f, 70f))
            moveTo(Offset(10f, 70f))
            up()
        }
        composeTestRule.runOnIdle {
            assertEquals(setOf(first.id, second.id), selected?.imageIds)
        }
    }

    @Test
    fun lassoResizeHandlePreviewsAndCommitsUniformScale() {
        val image = ImageBlock(
            id = ItemId("scale-image"),
            z = 0,
            x = 20f,
            y = 220f,
            width = 160f,
            height = 80f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(20f, 220f, 180f, 300f),
            imageIds = setOf(image.id)
        )
        val state = mutableStateOf(LassoState(selection = selection))
        var committedScale = 0f
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(width = 600.dp, height = 400.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(image),
                    state = state.value,
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onScaleChange = { state.value = state.value.copy(scale = it) },
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> },
                        onScale = { _, scale ->
                            committedScale = scale
                            state.value = LassoState()
                        }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(180f, 300f))
            moveBy(Offset(80f, 40f))
        }
        composeTestRule.waitForIdle()
        assertTrue(
            "Uniform scaling must preview while the pointer is down",
            state.value.scale > 1f
        )
        composeTestRule.onNodeWithTag("lasso").performTouchInput { up() }
        composeTestRule.runOnIdle {
            assertTrue(
                "Releasing the pointer must commit the uniform scale",
                committedScale > 1f
            )
        }
    }

    @Test
    fun sharedToolbarInvokesDuplicateLockHideAndOpacity() {
        val image = ImageBlock(
            id = ItemId("toolbar-image"),
            z = 0,
            x = 20f,
            y = 220f,
            width = 80f,
            height = 80f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(20f, 220f, 100f, 300f),
            imageIds = setOf(image.id)
        )
        var duplicated: LassoSelection? = null
        var locked: Pair<LassoSelection, Boolean>? = null
        var hidden: LassoSelection? = null
        var opacity: Pair<LassoSelection, Float>? = null
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(width = 600.dp, height = 400.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(image),
                    opacities = mapOf(image.id to 0.4f),
                    state = LassoState(selection = selection),
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onDuplicateSelection = { duplicated = it },
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> },
                        onSetLocked = { selected, value -> locked = selected to value },
                        onHide = { hidden = it },
                        onSetOpacity = { selected, value -> opacity = selected to value }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-duplicate").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("lasso-lock").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("lasso-hide").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("lasso-opacity").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("lasso-opacity-apply").performClick()
        composeTestRule.runOnIdle {
            assertEquals(selection, duplicated)
            assertEquals(selection to true, locked)
            assertEquals(selection, hidden)
            assertEquals(selection to 0.4f, opacity)
        }
    }

    @Test
    fun groupOverlayDrillsIntoAMemberAndClearsOnOutsideTap() {
        val image = ImageBlock(
            id = ItemId("drill-image"),
            z = 0,
            x = 20f,
            y = 220f,
            width = 80f,
            height = 80f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(20f, 220f, 100f, 300f),
            imageIds = setOf(image.id)
        )
        var drilled: ItemId? = null
        var cleared = false
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(image),
                    groupIds = mapOf(image.id to "group-1"),
                    state = LassoState(selection = selection),
                    allowLasso = false,
                    allowSelectionTap = true,
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> },
                        onDrillIn = { drilled = it },
                        onClearSelection = { cleared = true }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(60f, 250f))
            up()
        }
        composeTestRule.runOnIdle { assertEquals(image.id, drilled) }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(500f, 500f))
            up()
        }
        composeTestRule.runOnIdle { assertTrue(cleared) }
    }

    @Test
    fun lassoGroupActionPassesTheSelection() {
        var grouped: LassoSelection? = null
        val first = ImageBlock(
            id = ItemId("group-action-1"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val second = ImageBlock(
            id = ItemId("group-action-2"),
            z = 1,
            x = 100f,
            y = 20f,
            width = 40f,
            height = 40f,
            png = solidPng(),
            createdAt = Instant.EPOCH
        )
        val selection = LassoSelection(
            indices = emptySet(),
            bounds = PageBounds(20f, 20f, 140f, 60f),
            imageIds = setOf(first.id, second.id)
        )
        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    images = listOf(first, second),
                    state = LassoState(selection = selection),
                    actions = LassoActions(
                        onSelectionChange = {},
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> },
                        onGroup = { grouped = it }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-group").performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf(first.id, second.id), grouped?.imageIds)
        }
    }

    @Test
    fun lassoSelectsPlotObjects() {
        var selected: LassoSelection? = null
        val plot = dev.mnote.core.model.PlotBlock(
            id = ItemId("lasso-plot"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 100f,
            height = 60f,
            spec = dev.mnote.core.model.PlotSpec.Curve2D(
                expressionLatex = "x",
                xMin = 0.0,
                xMax = 1.0,
                series = listOf(
                    dev.mnote.core.model.PlotCurve2D(
                        label = "x",
                        points = listOf(
                            dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                            dev.mnote.core.model.PlotPoint2D(1.0, 1.0)
                        )
                    )
                )
            ),
            style = dev.mnote.core.model.PlotStyle(),
            createdAt = Instant.EPOCH
        )
        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(Color.White)
                    .testTag("lasso")
            ) {
                LassoOverlay(
                    pageScale = 1f,
                    strokes = remember { mutableStateListOf() },
                    selectableCount = 0,
                    plots = listOf(plot),
                    state = LassoState(),
                    actions = LassoActions(
                        onSelectionChange = { selected = it },
                        onDragOffsetChange = {},
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { _ -> }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso").performTouchInput {
            down(Offset(10f, 10f))
            moveTo(Offset(140f, 10f))
            moveTo(Offset(140f, 90f))
            moveTo(Offset(10f, 90f))
            up()
        }
        composeTestRule.runOnIdle {
            assertEquals(setOf(plot.id), selected?.plotIds)
        }
    }

    @Test
    fun lassoMathSelectionOffersDelete() {
        var deleted: LassoSelection? = null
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
                        onTransform = { _, _, _, _ -> },
                        onDuplicate = {},
                        onRecognize = {},
                        onRecognizeFormula = {},
                        onDelete = { deleted = it }
                    )
                )
            }
        }

        composeTestRule.onNodeWithTag("lasso-delete-selection").performScrollTo().performClick()
        composeTestRule.runOnIdle {
            assertEquals(setOf(math.id), deleted?.mathIds)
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
