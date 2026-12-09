package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hrm.latex.parser.model.LatexNode
import com.hrm.latex.renderer.editor.EditorState
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathVisualEditorTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tappingTheDenominatorMovesTheCaretIntoThatSlot() {
        val state = EditorState("\\frac{x}{y}")
        composeTestRule.setContent {
            Box(modifier = Modifier.size(500.dp)) {
                MathVisualEditor(
                    editorState = state,
                    config = LatexConfig(
                        fontSize = 40.sp,
                        theme = LatexTheme.light(),
                        accessibilityEnabled = false
                    ),
                    onStateChange = { _, _ -> },
                    onShowSource = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            state.layoutMap.size > 0
        }

        val fraction = state.document
            .children
            .filterIsInstance<LatexNode.Fraction>()
            .first()
        val denominator = fraction.denominator
        val denominatorRange = requireNotNull(denominator.sourceRange)
        val entries = composeTestRule.runOnIdle { state.layoutMap.entries() }
        val descendant = entries
            .filter { entry ->
                entry.node.sourceRange?.let { range ->
                    range.start >= denominatorRange.start && range.end <= denominatorRange.end
                } == true
            }
            .minByOrNull { it.width * it.height }
        val entry = descendant ?: entries.first { it.node === fraction }

        composeTestRule.onNodeWithTag("math-canvas").performTouchInput {
            val yFraction = if (descendant == null) 0.75f else 0.5f
            click(
                Offset(
                    entry.relX + entry.width / 2f,
                    entry.relY + entry.height * yFraction
                )
            )
        }

        composeTestRule.runOnIdle {
            val range = requireNotNull(denominator.sourceRange)
            assertTrue(
                "cursor ${state.cursorOffset} not in ${range.start}..${range.end}",
                state.cursorOffset in range.start..range.end
            )
        }
    }
}
