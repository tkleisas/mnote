package dev.mnote.app.ui.editor

import dev.mnote.app.ui.FakeNotebookRepository
import dev.mnote.app.ui.MainDispatcherRule
import dev.mnote.app.ui.editor.formula.FormulaAssistStatus
import dev.mnote.app.ui.editor.formula.FormulaBounds
import dev.mnote.app.ui.editor.formula.FormulaGhost
import dev.mnote.app.ui.editor.formula.formulaSourceStrokes
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class EditorFormulaActionsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now: Instant = Instant.parse("2026-12-16T12:00:00Z")

    @Test
    fun reRecognizedFormulaUpdatePreservesPlacementAndUndoes() = runTest {
        val repository = FakeNotebookRepository()
        val imported = repository.importNotebook(derivedFormulaArchive())
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val page = requireNotNull(viewModel.state.value.page)
        val before = page.mathBlocks.single()
        val draft = MathBlockDraft(
            latex = "x^3+1",
            svg = "<svg width=\"240\" height=\"60\"></svg>",
            svgWidth = 240f,
            svgHeight = 60f
        )

        viewModel.updateReRecognizedMathBlock(before, draft)

        val after = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        assertEquals("x^3+1", after.latex)
        assertEquals("<svg width=\"240\" height=\"60\"></svg>", after.svg)
        assertEquals(240f, after.svgWidth)
        assertEquals(60f, after.svgHeight)
        assertEquals(20f, after.x, 0.01f)
        assertEquals(35f, after.y, 0.01f)
        assertEquals(120f, after.width, 0.01f)
        assertEquals(30f, after.height, 0.01f)
        assertEquals(15f, after.rotationDegrees)
        assertEquals(before.id, after.id)
        assertEquals(before.sourceIds, after.sourceIds)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(after, repository.getPage(page.id)?.mathBlocks?.single())
        assertTrue(viewModel.state.value.canUndo)

        viewModel.undo()
        val undone = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        assertEquals(before, undone)
        assertEquals(before, repository.getPage(page.id)?.mathBlocks?.single())

        viewModel.redo()
        val redone = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        assertEquals(after, redone)
    }

    @Test
    fun regularMathEditIsUndoableAndInvalidDraftIsIgnored() = runTest {
        val repository = FakeNotebookRepository()
        val imported = repository.importNotebook(derivedFormulaArchive())
        val viewModel = EditorViewModel(imported.notebook.id, repository)
        val before = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        val draft = MathBlockDraft(
            latex = "x+2",
            svg = "<svg width=\"100\" height=\"40\"></svg>",
            svgWidth = 100f,
            svgHeight = 40f
        )

        viewModel.updateMathBlock(before, draft)
        val after = requireNotNull(viewModel.state.value.page?.mathBlocks?.single())
        assertEquals("x+2", after.latex)

        viewModel.undo()
        assertEquals("x^2", requireNotNull(viewModel.state.value.page?.mathBlocks?.single()).latex)
        viewModel.redo()
        assertEquals("x+2", requireNotNull(viewModel.state.value.page?.mathBlocks?.single()).latex)

        viewModel.updateReRecognizedMathBlock(
            after,
            draft.copy(svgWidth = 0f, svgHeight = 0f)
        )
        assertEquals("x+2", requireNotNull(viewModel.state.value.page?.mathBlocks?.single()).latex)
    }

    @Suppress("LongMethod")
    @Test
    fun formulaGhostCanBeEditedBeforeApprovalAndUndoes() = runTest {
        val repository = FakeNotebookRepository()
        val created = repository.createNotebook(
            "Ghost edit",
            PageSpec.A4_PORTRAIT,
            PageTemplate.BLANK
        )
        val viewModel = EditorViewModel(created.notebook.id, repository)
        viewModel.saveStrokes(listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec())))
        val page = requireNotNull(viewModel.state.value.page)
        val source = page.inkStrokes.single()
        val ghost = FormulaGhost(
            candidateId = 1,
            pageId = page.id,
            strokeIds = setOf(source.id),
            bounds = FormulaBounds(40f, 40f, 160f, 100f),
            latex = "x+1",
            svg = "<svg width=\"100\" height=\"40\"></svg>",
            svgWidth = 100f,
            svgHeight = 40f,
            x = 50f,
            y = 50f,
            width = 100f,
            height = 40f
        )
        viewModel.updateState {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    enabled = true,
                    status = FormulaAssistStatus.GHOST,
                    ghost = ghost
                )
            )
        }

        viewModel.editFormulaGhost()
        assertTrue(viewModel.state.value.formulaAssist.editingGhost)
        viewModel.cancelFormulaGhostEdit()
        assertFalse(viewModel.state.value.formulaAssist.editingGhost)
        viewModel.editFormulaGhost()

        viewModel.approveFormulaGhost(
            MathBlockDraft(
                latex = "x+2",
                svg = "<svg width=\"200\" height=\"100\"></svg>",
                svgWidth = 200f,
                svgHeight = 100f
            )
        )

        val approved = requireNotNull(viewModel.state.value.page)
        val math = approved.mathBlocks.single()
        assertEquals("x+2", math.latex)
        assertEquals(60f, math.x, 0.01f)
        assertEquals(50f, math.y, 0.01f)
        assertEquals(80f, math.width, 0.01f)
        assertEquals(40f, math.height, 0.01f)
        assertEquals(setOf(source.id), math.sourceIds)
        assertTrue(approved.inkStrokes.isEmpty())
        assertEquals(setOf(source.id), approved.hiddenInkStrokes.map { it.id }.toSet())
        assertFalse(viewModel.state.value.formulaAssist.editingGhost)
        assertEquals(null, viewModel.state.value.formulaAssist.ghost)

        viewModel.undo()
        val undone = requireNotNull(viewModel.state.value.page)
        assertTrue(undone.mathBlocks.isEmpty())
        assertEquals(setOf(source.id), undone.inkStrokes.map { it.id }.toSet())
        assertTrue(undone.hiddenInkStrokes.isEmpty())

        viewModel.redo()
        val redone = requireNotNull(viewModel.state.value.page)
        assertEquals("x+2", redone.mathBlocks.single().latex)
        assertEquals(setOf(source.id), redone.hiddenInkStrokes.map { it.id }.toSet())
    }

    @Test
    fun sourceStrokeLookupCombinesHiddenAndVisibleSources() {
        val first = stroke("a", z = 0)
        val second = stroke("b", z = 1)
        val unrelated = stroke("c", z = 2)
        val block = MathBlock(
            id = ItemId("math"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 10f,
            height = 10f,
            latex = "x",
            svg = "<svg/>",
            svgWidth = 10f,
            svgHeight = 10f,
            createdAt = now,
            sourceIds = setOf(first.id, second.id)
        )
        val page = Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(second, unrelated),
            hiddenInkStrokes = listOf(first, second)
        )

        assertEquals(listOf(first.id, second.id), formulaSourceStrokes(page, block).map { it.id })
    }

    private fun derivedFormulaArchive(): NotebookArchive {
        val notebook = Notebook(
            id = NotebookId("formula-notebook"),
            title = "Formula actions",
            pageSpec = PageSpec.A4_PORTRAIT,
            defaultTemplate = PageTemplate.BLANK,
            createdAt = now,
            updatedAt = now
        )
        val source = stroke("source", z = 0)
        val math = MathBlock(
            id = ItemId("source-math"),
            z = 0,
            x = 20f,
            y = 30f,
            width = 120f,
            height = 40f,
            latex = "x^2",
            svg = "<svg width=\"120\" height=\"40\"></svg>",
            svgWidth = 120f,
            svgHeight = 40f,
            createdAt = now,
            sourceIds = setOf(source.id),
            rotationDegrees = 15f
        )
        val page = Page(
            id = PageId("formula-page"),
            notebookId = notebook.id,
            position = 0,
            spec = PageSpec.A4_PORTRAIT,
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = emptyList(),
            mathBlocks = listOf(math),
            hiddenInkStrokes = listOf(source)
        )
        return NotebookArchive(notebook, listOf(page))
    }

    private fun stroke(id: String, z: Int): InkStroke = InkStroke(
        id = ItemId(id),
        z = z,
        input = byteArrayOf(1, 2, 3),
        brush = BrushSpec(),
        createdAt = now
    )
}
