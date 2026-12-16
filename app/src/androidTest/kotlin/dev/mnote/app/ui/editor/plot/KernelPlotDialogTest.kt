package dev.mnote.app.ui.editor.plot

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import dev.mnote.app.kernel.KernelPlotRange
import dev.mnote.core.kernel.KernelOperation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class KernelPlotDialogTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun confirmsTwoDimensionalKernelPlotRange() {
        var range: KernelPlotRange? = null
        composeTestRule.setContent {
            KernelPlotDialog(
                sourceLatex = "x^2",
                initialOperation = KernelOperation.PLOT_2D,
                onConfirm = { range = it },
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("kernel-plot-insert").performClick()
        composeTestRule.runOnIdle {
            val confirmed = requireNotNull(range)
            assertEquals(-5.0, confirmed.xMin, 0.0)
            assertEquals(5.0, confirmed.xMax, 0.0)
            assertNull(confirmed.yMin)
            assertNull(confirmed.yMax)
        }
    }

    @Test
    fun switchesToThreeDimensionalRange() {
        var range: KernelPlotRange? = null
        composeTestRule.setContent {
            KernelPlotDialog(
                sourceLatex = "x^2+y^2",
                initialOperation = KernelOperation.PLOT_2D,
                onConfirm = { range = it },
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("kernel-plot-3d").performClick()
        composeTestRule.onNodeWithTag("kernel-plot-y-min").performTextReplacement("-2")
        composeTestRule.onNodeWithTag("kernel-plot-y-max").performTextReplacement("2")
        composeTestRule.onNodeWithTag("kernel-plot-insert").performClick()
        composeTestRule.runOnIdle {
            val confirmed = requireNotNull(range)
            assertEquals(-2.0, confirmed.yMin ?: Double.NaN, 0.0)
            assertEquals(2.0, confirmed.yMax ?: Double.NaN, 0.0)
        }
    }

    @Test
    fun invalidRangeDisablesInsert() {
        composeTestRule.setContent {
            KernelPlotDialog(
                sourceLatex = "x^2",
                initialOperation = KernelOperation.PLOT_2D,
                onConfirm = {},
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithTag("kernel-plot-x-min").performTextReplacement("10")
        composeTestRule.onNodeWithTag("kernel-plot-insert").assertIsNotEnabled()
    }
}
