package dev.mnote.app.ui.editor.math

import android.content.res.Configuration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class MathEditorLayoutPolicyTest {
    @Test
    fun `landscape is side by side and portrait is stacked`() {
        assertEquals(
            MathEditorSplit.SIDE_BY_SIDE,
            mathEditorSplit(Configuration.ORIENTATION_LANDSCAPE)
        )
        assertEquals(
            MathEditorSplit.STACKED,
            mathEditorSplit(Configuration.ORIENTATION_PORTRAIT)
        )
    }

    @Test
    fun `only the stacked layout collapses the preview for the keyboard`() {
        assertTrue(shouldCompactPreview(MathEditorSplit.STACKED, keyboardVisible = true))
        assertFalse(shouldCompactPreview(MathEditorSplit.STACKED, keyboardVisible = false))
        assertFalse(shouldCompactPreview(MathEditorSplit.SIDE_BY_SIDE, keyboardVisible = true))
    }
}
