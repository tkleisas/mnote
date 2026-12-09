package dev.mnote.app.ui.editor.math

import com.hrm.latex.parser.SourceMapper
import com.hrm.latex.parser.model.LatexNode

/**
 * Slot navigation for the native visual editor.
 *
 * The renderer ships a small slot navigator that covers fractions, scripts,
 * roots, and big operators. The visual editor also needs matrices, cases,
 * aligned/split environments, delimited groups, accents, and text runs, so this
 * keeps the same source-offset contract and extends the ordered-slot list.
 *
 * Environment cells are parser Group nodes without their own source range. In
 * that case the range is recovered from the cell's descendants so the caret can
 * still move between cells.
 */
internal object MathSlotNavigator {
    private data class Slot(val start: Int, val end: Int, val braced: Boolean)

    fun nextSlotOffset(cursorOffset: Int, document: LatexNode): Int? = SourceMapper.nodePathAt(document, cursorOffset)
        .asReversed()
        .firstNotNullOfOrNull { node -> nextSlotInNode(cursorOffset, node) }

    @Suppress("NestedBlockDepth")
    private fun nextSlotInNode(cursorOffset: Int, node: LatexNode): Int? = orderedSlots(node)?.let { slots ->
        node.sourceRange?.let { nodeRange ->
            val currentSlotIndex = findCurrentSlot(cursorOffset, slots)
            if (currentSlotIndex in 0 until slots.lastIndex) {
                val next = slots[currentSlotIndex + 1]
                if (next.braced) next.start + 1 else next.start
            } else {
                nodeRange.end
            }
        }
    }

    /**
     * Returns the editable child slots of a node in source order.
     *
     * Slot order is derived from source ranges rather than semantic order so
     * exponent-first constructs such as `\sqrt[n]{x}` and row-major
     * environments behave the way the source reads.
     */
    @Suppress("CyclomaticComplexMethod")
    private fun orderedSlots(node: LatexNode): List<Slot>? {
        val slots: List<LatexNode> = when (node) {
            is LatexNode.Fraction -> listOf(node.numerator, node.denominator)
            is LatexNode.Superscript -> listOf(node.exponent)
            is LatexNode.Subscript -> listOf(node.index)
            is LatexNode.Root -> listOfNotNull(node.index, node.content)
            is LatexNode.BigOperator -> listOfNotNull(node.subscript, node.superscript)
            is LatexNode.Binomial -> listOf(node.top, node.bottom)
            is LatexNode.Accent -> listOf(node.content)
            is LatexNode.Stack -> listOfNotNull(node.above, node.base, node.below)
            is LatexNode.ExtensibleArrow -> listOfNotNull(node.content, node.below)
            is LatexNode.Matrix -> node.rows.flatten()
            is LatexNode.Array -> node.rows.flatten()
            is LatexNode.Aligned -> node.rows.flatten()
            is LatexNode.Split -> node.rows.flatten()
            is LatexNode.Eqnarray -> node.rows.flatten()
            is LatexNode.Substack -> node.rows.flatten()
            is LatexNode.Cases -> node.cases.flatMap { listOf(it.first, it.second) }
            is LatexNode.Multline -> node.lines
            is LatexNode.Delimited -> node.content
            is LatexNode.Environment -> node.content
            is LatexNode.TextMode -> node.content
            is LatexNode.Style -> node.content
            is LatexNode.MathClass -> node.content
            is LatexNode.Color -> node.content
            is LatexNode.FontSize -> node.content
            is LatexNode.MathStyle -> node.content
            is LatexNode.Subequations -> node.content
            is LatexNode.Boxed -> node.content
            is LatexNode.Enclose -> node.content
            is LatexNode.Smash -> node.content
            is LatexNode.Phantom -> node.content
            is LatexNode.VPhantom -> node.content
            is LatexNode.Negation -> listOf(node.content)
            is LatexNode.Tag -> listOf(node.label)
            else -> return null
        }
        return slots
            .mapNotNull(::slotFor)
            .sortedBy { it.start }
            .ifEmpty { null }
    }

    private fun slotFor(node: LatexNode): Slot? {
        val range = node.sourceRange
        return if (range != null) {
            Slot(start = range.start, end = range.end, braced = node is LatexNode.Group)
        } else {
            mergedRange(node)?.let { Slot(start = it.first, end = it.last, braced = false) }
        }
    }

    private fun mergedRange(node: LatexNode): IntRange? {
        val ranges = node.children().mapNotNull(::mergedRange)
        return if (ranges.isEmpty()) {
            node.sourceRange?.let { it.start..it.end }
        } else {
            ranges.minOf { it.first }..ranges.maxOf { it.last }
        }
    }

    private fun findCurrentSlot(cursorOffset: Int, slots: List<Slot>): Int {
        slots.forEachIndexed { index, slot ->
            if (cursorOffset in slot.start..slot.end) return index
        }
        return -1
    }
}
