package dev.mnote.app.ui.editor.ink

import android.graphics.Bitmap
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
import androidx.compose.ui.unit.dp
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class PageContentCanvasTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun lassoDragKeepsPendingSaveStrokesVisible() {
        val now = Instant.EPOCH
        val persisted = inkStroke("persisted", y = 20f, now)
        val pendingSave = inkStroke("pending", y = 120f, now)
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec(200f, 200f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(persisted)
        )
        val persistedStroke = requireNotNull(persisted.toInkStroke())
        val pendingStroke = requireNotNull(pendingSave.toInkStroke())
        val lasso = LassoState(
            selection = LassoSelection(
                indices = setOf(0),
                bounds = PageBounds(0f, 0f, 200f, 40f)
            ),
            dragOffset = Offset(0f, 40f)
        )

        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .testTag("page-content")
            ) {
                PageContentCanvas(
                    page = page,
                    pageScale = 1f,
                    strokes = listOf(persistedStroke, pendingStroke),
                    decodedStrokes = mapOf(persisted.id to persistedStroke),
                    indexById = mapOf(persisted.id to 0),
                    persistedDecodedCount = 1,
                    contentSignature = 0,
                    showMeasurements = false,
                    excludedShapeIds = emptySet(),
                    excludedMathIds = emptySet(),
                    excludedImageIds = emptySet(),
                    excludedPlotIds = emptySet(),
                    lassoState = lasso,
                    cache = PageContentCache(),
                    cacheRevision = 0
                )
            }
        }
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule
            .onNodeWithTag("page-content")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "A stroke awaiting save must remain visible during a lasso drag",
                Color.White.toArgb(),
                bitmap.getPixel(100, 120)
            )
            assertNotEquals(
                "The selected persisted stroke should follow the lasso offset",
                Color.White.toArgb(),
                bitmap.getPixel(100, 60)
            )
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun lassoRotationKeepsSelectedStrokePreviewAligned() {
        val now = Instant.EPOCH
        val persisted = inkStroke("persisted", y = 20f, now)
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec(200f, 200f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(persisted)
        )
        val persistedStroke = requireNotNull(persisted.toInkStroke())
        val lasso = LassoState(
            selection = LassoSelection(
                indices = setOf(0),
                bounds = PageBounds(0f, 0f, 200f, 100f)
            ),
            rotationDegrees = 90f
        )

        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .testTag("page-content")
            ) {
                PageContentCanvas(
                    page = page,
                    pageScale = 1f,
                    strokes = listOf(persistedStroke),
                    decodedStrokes = mapOf(persisted.id to persistedStroke),
                    indexById = mapOf(persisted.id to 0),
                    persistedDecodedCount = 1,
                    contentSignature = 0,
                    showMeasurements = false,
                    excludedShapeIds = emptySet(),
                    excludedMathIds = emptySet(),
                    excludedImageIds = emptySet(),
                    excludedPlotIds = emptySet(),
                    lassoState = lasso,
                    cache = PageContentCache(),
                    cacheRevision = 0
                )
            }
        }
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule
            .onNodeWithTag("page-content")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertNotEquals(
                "The selected stroke should rotate around the lasso center",
                Color.White.toArgb(),
                bitmap.getPixel(130, 50)
            )
            assertEquals(
                "The unrotated stroke should not remain at its original position",
                Color.White.toArgb(),
                bitmap.getPixel(100, 20)
            )
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun excludedImagesAreNotDrawnDuringPreview() {
        val now = Instant.EPOCH
        val png = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(android.graphics.Color.GREEN)
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            } finally {
                bitmap.recycle()
            }
            output.toByteArray()
        }
        val image = ImageBlock(
            id = ItemId("preview-image"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 60f,
            height = 60f,
            png = png,
            createdAt = now
        )
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec(200f, 200f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            images = listOf(image)
        )

        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .testTag("page-content")
            ) {
                PageContentCanvas(
                    page = page,
                    pageScale = 1f,
                    strokes = emptyList(),
                    decodedStrokes = emptyMap(),
                    indexById = emptyMap(),
                    persistedDecodedCount = 0,
                    contentSignature = 0,
                    showMeasurements = false,
                    excludedShapeIds = emptySet(),
                    excludedMathIds = emptySet(),
                    excludedImageIds = setOf(image.id),
                    excludedPlotIds = emptySet(),
                    lassoState = LassoState(),
                    cache = PageContentCache(),
                    cacheRevision = 0
                )
            }
        }
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule
            .onNodeWithTag("page-content")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertEquals(
                "An excluded image must not be drawn from cached content",
                Color.White.toArgb(),
                bitmap.getPixel(50, 50)
            )
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun hiddenAndTranslucentImagesRespectPageMetadata() {
        val now = Instant.EPOCH
        val png = solidGreenPng()
        val hiddenImage = ImageBlock(
            id = ItemId("hidden-image"),
            z = 0,
            x = 20f,
            y = 20f,
            width = 60f,
            height = 60f,
            png = png,
            createdAt = now
        )
        val translucentImage = ImageBlock(
            id = ItemId("translucent-image"),
            z = 1,
            x = 100f,
            y = 20f,
            width = 60f,
            height = 60f,
            png = png,
            createdAt = now
        )
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec(200f, 200f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            images = listOf(hiddenImage, translucentImage),
            hiddenIds = setOf(hiddenImage.id),
            opacities = mapOf(translucentImage.id to 0.5f)
        )

        composeTestRule.setContent {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .testTag("page-content")
            ) {
                PageContentCanvas(
                    page = page,
                    pageScale = 1f,
                    strokes = emptyList(),
                    decodedStrokes = emptyMap(),
                    indexById = emptyMap(),
                    persistedDecodedCount = 0,
                    contentSignature = 0,
                    showMeasurements = false,
                    excludedShapeIds = emptySet(),
                    excludedMathIds = emptySet(),
                    excludedImageIds = emptySet(),
                    excludedPlotIds = emptySet(),
                    lassoState = LassoState(),
                    cache = PageContentCache(),
                    cacheRevision = 0
                )
            }
        }
        composeTestRule.waitForIdle()

        val bitmap = composeTestRule
            .onNodeWithTag("page-content")
            .captureToImage()
            .asAndroidBitmap()
        try {
            assertEquals(
                Color.White.toArgb(),
                bitmap.getPixel(50, 50)
            )
            val translucentPixel = bitmap.getPixel(130, 50)
            assertNotEquals(android.graphics.Color.GREEN, translucentPixel)
            assertNotEquals(Color.White.toArgb(), translucentPixel)
        } finally {
            bitmap.recycle()
        }
    }

    private fun solidGreenPng(): ByteArray = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(android.graphics.Color.GREEN)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        } finally {
            bitmap.recycle()
        }
        output.toByteArray()
    }

    private fun inkStroke(id: String, y: Float, now: Instant): InkStroke {
        val batch = MutableStrokeInputBatch()
        listOf(20f, 60f, 100f, 140f, 180f).forEachIndexed { index, x ->
            batch.add(InputToolType.STYLUS, x, y, index.toLong())
        }
        val output = ByteArrayOutputStream()
        batch.encode(output)
        return InkStroke(
            id = ItemId(id),
            z = 0,
            input = output.toByteArray(),
            brush = BrushSpec(
                colorArgb = Color.Black.toArgb(),
                sizePt = 20f,
                epsilon = 0.1f
            ),
            createdAt = now
        )
    }
}
