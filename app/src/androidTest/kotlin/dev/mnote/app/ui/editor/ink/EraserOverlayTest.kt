package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.ink.strokes.Stroke
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EraserOverlayTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tappingAShapeEdgeRequestsShapeErase() {
        var erased: Set<ItemId>? = null
        val shape = GeometryShape(
            id = ItemId("shape-1"),
            z = 0,
            kind = GeometryKind.LINE,
            points = listOf(ShapePoint(50f, 50f), ShapePoint(150f, 50f)),
            style = GeometryStyle(
                strokeColorArgb = 0xFF000000.toInt(),
                strokeWidthPt = 2f
            ),
            createdAt = Instant.EPOCH
        )
        val strokes = mutableStateListOf<Stroke>()

        composeTestRule.setContent {
            Box(modifier = Modifier.size(300.dp)) {
                EraserOverlay(
                    pageScale = 1f,
                    strokes = strokes,
                    shapes = listOf(shape),
                    onErase = {},
                    onEraseShapes = { erased = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("eraser-overlay").performTouchInput {
            click(Offset(100f, 50f))
        }

        composeTestRule.runOnIdle {
            assertEquals(setOf(shape.id), erased)
        }
    }
}
