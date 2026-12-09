package dev.mnote.app.ui.editor.math

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class MathLatexSupportTest {
    @Test
    fun `complete formula has no blocking diagnostics`() {
        assertFalse(MathLatexSupport.hasBlockingErrors("\\frac{x}{y}"))
        assertFalse(MathLatexSupport.hasBlockingErrors("\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}"))
    }

    @Test
    fun `missing braces are blocking`() {
        assertTrue(MathLatexSupport.hasBlockingErrors("\\frac{"))
        assertTrue(MathLatexSupport.hasBlockingErrors("\\text{"))
    }

    @Test
    fun `blank source is not blocking`() {
        assertFalse(MathLatexSupport.hasBlockingErrors(""))
    }
}
