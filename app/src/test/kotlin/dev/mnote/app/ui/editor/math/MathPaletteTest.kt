package dev.mnote.app.ui.editor.math

import com.hrm.latex.parser.LatexParser
import com.hrm.latex.parser.model.LatexNode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class MathPaletteTest {
    private val parser = LatexParser()

    @Test
    fun `all palette carets are inside their inserted text`() {
        mathPaletteCategories.flatMap { it.items }.forEach { item ->
            assertTrue(item.cursorOffset in 0..item.latex.length, item.label)
            assertFalse(item.latex.contains('\u0001'), item.label)
            assertTrue(item.label.isNotBlank(), item.latex)
        }
    }

    @Test
    fun `simple commands gain a trailing separator`() {
        val alpha = item("alpha")
        assertEquals("\\alpha ", alpha.latex)
        assertEquals(alpha.latex.length, alpha.cursorOffset)
    }

    @Test
    fun `every palette formula parses`() {
        mathPaletteCategories.flatMap { it.items }.forEach { item ->
            val document = parser.parse(item.latex)
            assertTrue(document.children.isNotEmpty(), item.label)
        }
    }

    @Test
    fun `representative structures produce the expected ast`() {
        assertTrue(firstChild("\\frac{}{}") is LatexNode.Fraction)
        assertTrue(firstChild("\\sqrt{}") is LatexNode.Root)
        assertTrue(firstChild("\\sum_{}^{}") is LatexNode.BigOperator)
        assertTrue(firstChild("\\left( \\right)") is LatexNode.Delimited)
        assertTrue(firstChild("\\hat{}") is LatexNode.Accent)
        assertTrue(firstChild("\\text{}") is LatexNode.TextMode)
        assertTrue(firstChild("\\begin{cases} {} & {} \\\\ {} & {} \\end{cases}") is LatexNode.Cases)
        assertTrue(firstChild("\\begin{aligned} {} & {} \\\\ {} & {} \\end{aligned}") is LatexNode.Aligned)
        assertTrue(firstChild("\\begin{pmatrix} {} & {} \\\\ {} & {} \\end{pmatrix}") is LatexNode.Matrix)
    }

    @Test
    fun `environment templates expose four navigable cells`() {
        val labels = listOf(
            "Matrix",
            "Parenthesised matrix",
            "Bracketed matrix",
            "Determinant matrix",
            "Cases",
            "Aligned",
            "Array",
            "Split"
        )
        labels.forEach { label ->
            val item = item(label)
            val document = parser.parse(item.latex)
            var cursor = item.cursorOffset
            val visited = mutableListOf<Int>()
            repeat(4) {
                val next = MathSlotNavigator.nextSlotOffset(cursor, document)
                if (next != null) {
                    visited += next
                    cursor = next
                }
            }
            assertEquals(4, visited.size, label)
        }
    }

    private fun firstChild(latex: String): LatexNode = parser.parse(latex).children.first()

    private fun item(label: String): MathPaletteItem = requireNotNull(
        mathPaletteCategories.flatMap { it.items }.firstOrNull { it.label == label }
    )
}
