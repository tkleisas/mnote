package dev.mnote.app.ui.editor.plot

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class PlotStyleDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val plot = PlotBlock(
        id = ItemId("plot-1"),
        z = 0,
        x = 0f,
        y = 0f,
        width = 200f,
        height = 120f,
        spec = PlotSpec.Curve2D(
            expressionLatex = "x",
            xMin = 0.0,
            xMax = 1.0,
            series = listOf(
                PlotCurve2D(
                    label = "x",
                    points = listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 1.0)),
                    style = PlotSeriesStyle(colorArgb = 0xFF1565C0.toInt())
                )
            )
        ),
        style = PlotStyle(title = "Old"),
        createdAt = Instant.EPOCH
    )

    @Test
    fun recomputesAStaleLinkedPlotAndAppliesIt() {
        val source = MathBlock(
            id = ItemId("source-math"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 40f,
            height = 20f,
            latex = "x^2",
            svg = "<svg width=\"40\" height=\"20\"></svg>",
            svgWidth = 40f,
            svgHeight = 20f,
            createdAt = Instant.EPOCH
        )
        val linked = plot.copy(
            sourceMathId = source.id,
            sourceRevision = "x"
        )
        var updated: PlotBlock? = null
        composeTestRule.setContent {
            PlotStyleDialog(
                plot = linked,
                onConfirm = { updated = it },
                onDismiss = {},
                sourceMath = source
            )
        }

        composeTestRule.onNodeWithTag("plot-recompute").performClick()
        composeTestRule.onNodeWithTag("plot-style-apply").performClick()
        composeTestRule.runOnIdle {
            assertNotNull(updated)
            assertEquals("x^2", updated?.sourceRevision)
            val spec = updated?.spec as? PlotSpec.Curve2D
            assertEquals("x^2", spec?.expressionLatex)
            assertEquals(1.0, spec?.series?.single()?.points?.last()?.y)
        }
    }

    @Test
    fun zOrderButtonsInvokeCallbacks() {
        var front = 0
        var back = 0
        composeTestRule.setContent {
            PlotStyleDialog(
                plot = plot,
                onConfirm = {},
                onDismiss = {},
                onBringToFront = { front++ },
                onSendToBack = { back++ }
            )
        }

        composeTestRule.onNodeWithTag("plot-bring-front").performClick()
        composeTestRule.onNodeWithTag("plot-send-back").performClick()
        composeTestRule.runOnIdle {
            assertEquals(1, front)
            assertEquals(1, back)
        }
    }

    @Test
    fun editsTitleAndSeriesColor() {
        var updated: PlotBlock? = null
        composeTestRule.setContent {
            PlotStyleDialog(plot = plot, onConfirm = { updated = it }, onDismiss = {})
        }

        composeTestRule.onNodeWithTag("plot-style-title").performTextReplacement("New title")
        composeTestRule.onNodeWithTag("plot-color-${0xFFC62828.toInt()}").performClick()
        composeTestRule.onNodeWithTag("plot-style-apply").performClick()
        composeTestRule.runOnIdle {
            assertNotNull(updated)
            assertEquals("New title", updated?.style?.title)
            val spec = updated?.spec as? PlotSpec.Curve2D
            assertEquals(0xFFC62828.toInt(), spec?.series?.single()?.style?.colorArgb)
        }
    }
}
