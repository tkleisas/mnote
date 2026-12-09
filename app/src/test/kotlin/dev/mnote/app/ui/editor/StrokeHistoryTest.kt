package dev.mnote.app.ui.editor

import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class StrokeHistoryTest {
    private fun stroke(id: String) = InkStroke(
        id = ItemId(id),
        z = 0,
        input = byteArrayOf(1),
        brush = BrushSpec(),
        createdAt = Instant.parse("2026-12-09T10:00:00Z")
    )

    @Test
    fun `records edits and moves them between undo and redo`() {
        val history = StrokeHistory()
        val edit = StrokeEdit.Added(listOf(stroke("stroke-1")))

        history.record(edit)

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(edit, history.takeUndo())
        assertFalse(history.canUndo)

        history.pushRedo(edit)
        assertTrue(history.canRedo)
        assertEquals(edit, history.takeRedo())
    }

    @Test
    fun `a new edit clears redo`() {
        val history = StrokeHistory()
        history.record(StrokeEdit.Added(listOf(stroke("stroke-1"))))
        history.pushRedo(StrokeEdit.Added(listOf(stroke("stroke-2"))))

        history.record(StrokeEdit.Removed(listOf(stroke("stroke-3"))))

        assertFalse(history.canRedo)
        assertTrue(history.canUndo)
    }

    @Test
    fun `failed history moves can be pushed back`() {
        val history = StrokeHistory()
        val edit = StrokeEdit.Removed(listOf(stroke("stroke-1")))
        history.record(edit)

        val taken = history.takeUndo()
        history.pushUndo(requireNotNull(taken))

        assertTrue(history.canUndo)
        assertNull(history.takeRedo())
    }

    @Test
    fun `history is capped`() {
        val history = StrokeHistory(limit = 2)
        repeat(3) { index ->
            history.record(StrokeEdit.Added(listOf(stroke("stroke-$index"))))
        }

        assertEquals("stroke-2", (history.takeUndo() as StrokeEdit.Added).strokes.single().id.value)
        assertEquals("stroke-1", (history.takeUndo() as StrokeEdit.Added).strokes.single().id.value)
        assertNull(history.takeUndo())
    }
}
