package dev.mnote.app.ui.editor.math

import com.hrm.latex.parser.LatexParser
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class MathSlotNavigatorTest {
    private val parser = LatexParser()

    @Test
    fun `fraction advances from numerator to denominator to the end`() {
        val text = "\\frac{}{}"
        val document = parser.parse(text)
        val numeratorCaret = text.indexOf("{}") + 1

        val denominatorCaret = MathSlotNavigator.nextSlotOffset(numeratorCaret, document)
        assertEquals(text.indexOf("{}", numeratorCaret) + 1, denominatorCaret)
        assertEquals(
            text.length,
            MathSlotNavigator.nextSlotOffset(requireNotNull(denominatorCaret), document)
        )
    }

    @Test
    fun `root advances from index to content`() {
        val text = "\\sqrt[3]{x}"
        val document = parser.parse(text)

        val contentCaret = MathSlotNavigator.nextSlotOffset(
            text.indexOf('3') + 1,
            document
        )
        assertEquals(text.indexOf('x'), contentCaret)
        assertEquals(
            text.length,
            MathSlotNavigator.nextSlotOffset(requireNotNull(contentCaret), document)
        )
    }

    @Test
    fun `matrix cells advance in source order`() {
        val text = "\\begin{pmatrix}1&2\\\\3&4\\end{pmatrix}"
        val document = parser.parse(text)
        var cursor = text.indexOf('1') + 1
        val visited = mutableListOf<Int>()

        while (true) {
            val next = MathSlotNavigator.nextSlotOffset(cursor, document) ?: break
            visited += next
            cursor = next
            assertTrue(visited.size < 12)
        }

        assertEquals(
            listOf(
                text.indexOf('2'),
                text.indexOf('3'),
                text.indexOf('4'),
                text.length
            ),
            visited
        )
    }

    @Test
    fun `cases environment advances through expression and condition cells`() {
        val text = "\\begin{cases}1&2\\\\3&4\\end{cases}"
        val document = parser.parse(text)
        var cursor = text.indexOf('1') + 1
        val visited = mutableListOf<Int>()

        while (true) {
            val next = MathSlotNavigator.nextSlotOffset(cursor, document) ?: break
            visited += next
            cursor = next
            assertTrue(visited.size < 12)
        }

        assertEquals(text.length, visited.last())
        assertTrue(visited.size >= 4)
        assertEquals(visited.sorted(), visited)
    }

    @Test
    fun `aligned environment advances monotonically`() {
        val text = "\\begin{aligned}1&=2\\\\3&=4\\end{aligned}"
        val document = parser.parse(text)
        var cursor = text.indexOf('1') + 1
        val visited = mutableListOf<Int>()

        while (true) {
            val next = MathSlotNavigator.nextSlotOffset(cursor, document) ?: break
            visited += next
            cursor = next
            assertTrue(visited.size < 12)
        }

        assertEquals(visited.sorted(), visited)
        assertEquals(text.length, visited.last())
    }

    @Test
    fun `plain text has no next slot`() {
        val document = parser.parse("x+y=1")
        assertNull(MathSlotNavigator.nextSlotOffset(2, document))
    }
}
