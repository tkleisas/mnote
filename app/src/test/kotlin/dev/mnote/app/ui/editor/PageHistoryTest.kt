package dev.mnote.app.ui.editor

import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class PageHistoryTest {
    private fun stroke(id: String) = InkStroke(
        id = ItemId(id),
        z = 0,
        input = byteArrayOf(1),
        brush = BrushSpec(),
        createdAt = Instant.parse("2026-12-09T10:00:00Z")
    )

    private fun shape(id: String) = GeometryShape(
        id = ItemId(id),
        z = 0,
        kind = GeometryKind.LINE,
        points = listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f)),
        style = GeometryStyle(strokeColorArgb = 0, strokeWidthPt = 1f),
        createdAt = Instant.parse("2026-12-09T10:00:00Z")
    )

    @Test
    fun `records edits and moves them between undo and redo`() {
        val history = PageHistory()
        val edit = PageEdit.Ink(StrokeEdit.Added(listOf(stroke("stroke-1"))))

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
        val history = PageHistory()
        history.record(PageEdit.Ink(StrokeEdit.Added(listOf(stroke("stroke-1")))))
        history.pushRedo(PageEdit.Ink(StrokeEdit.Added(listOf(stroke("stroke-2")))))

        history.record(PageEdit.ShapeAdded(shape("shape-1")))

        assertFalse(history.canRedo)
        assertTrue(history.canUndo)
    }

    @Test
    fun `failed history moves can be pushed back`() {
        val history = PageHistory()
        val edit = PageEdit.Ink(StrokeEdit.Removed(listOf(stroke("stroke-1"))))
        history.record(edit)

        val taken = history.takeUndo()
        history.pushUndo(requireNotNull(taken))

        assertTrue(history.canUndo)
        assertNull(history.takeRedo())
    }

    @Test
    fun `ink and shape edits share one chronology`() {
        val history = PageHistory()
        history.record(PageEdit.Ink(StrokeEdit.Added(listOf(stroke("stroke-1")))))
        history.record(PageEdit.ShapeAdded(shape("shape-1")))

        assertTrue(history.takeUndo() is PageEdit.ShapeAdded)
        assertTrue(history.takeUndo() is PageEdit.Ink)
    }

    @Test
    fun `history is capped`() {
        val history = PageHistory(limit = 2)
        repeat(3) { index ->
            history.record(PageEdit.Ink(StrokeEdit.Added(listOf(stroke("stroke-$index")))))
        }

        assertEquals(
            "stroke-2",
            ((history.takeUndo() as PageEdit.Ink).edit as StrokeEdit.Added)
                .strokes.single().id.value
        )
        assertEquals(
            "stroke-1",
            ((history.takeUndo() as PageEdit.Ink).edit as StrokeEdit.Added)
                .strokes.single().id.value
        )
        assertNull(history.takeUndo())
    }
}
