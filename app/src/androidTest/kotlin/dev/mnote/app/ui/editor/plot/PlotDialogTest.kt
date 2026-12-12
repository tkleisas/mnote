package dev.mnote.app.ui.editor.plot

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlotDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val page = Page(
        id = PageId("page"),
        notebookId = NotebookId("notebook"),
        position = 0,
        spec = PageSpec.A4_PORTRAIT,
        background = PageTemplate.BLANK,
        notes = "",
        inkStrokes = emptyList()
    )

    @Test
    fun insertsATwoDimensionalPlotFromTheDefaultExpression() {
        var inserted: NewPlotBlock? = null
        composeTestRule.setContent {
            PlotDialog(page = page, onConfirm = { inserted = it }, onDismiss = {})
        }

        composeTestRule.onNodeWithTag("plot-insert").performClick()
        composeTestRule.runOnIdle {
            assertNotNull(inserted)
            assertTrue(inserted?.spec is PlotSpec.Curve2D)
            assertTrue((inserted?.width ?: 0f) > 0f)
        }
    }

    @Test
    fun linksTheInsertedPlotToItsSourceFormula() {
        var inserted: NewPlotBlock? = null
        val sourceId = dev.mnote.core.model.ItemId("source-math")
        composeTestRule.setContent {
            PlotDialog(
                page = page,
                onConfirm = { inserted = it },
                onDismiss = {},
                initialExpression = "x^2",
                sourceMathId = sourceId,
                sourceRevision = "x^2"
            )
        }

        composeTestRule.onNodeWithTag("plot-insert").performClick()
        composeTestRule.runOnIdle {
            assertEquals(sourceId, inserted?.sourceMathId)
            assertEquals("x^2", inserted?.sourceRevision)
        }
    }

    @Test
    fun switchingTo3dInsertsASurface() {
        var inserted: NewPlotBlock? = null
        composeTestRule.setContent {
            PlotDialog(page = page, onConfirm = { inserted = it }, onDismiss = {})
        }

        composeTestRule.onNodeWithTag("plot-type-3d").performClick()
        composeTestRule.onNodeWithTag("plot-expression")
            .performTextReplacement("x^2+y^2")
        composeTestRule.onNodeWithTag("plot-insert").performClick()
        composeTestRule.runOnIdle {
            assertTrue(inserted?.spec is PlotSpec.Surface3D)
            assertEquals(page.id, page.id)
        }
    }
}
