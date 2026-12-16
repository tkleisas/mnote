package dev.mnote.core.data

import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.IdGenerator
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NewMathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageObjectMetadata
import dev.mnote.core.model.PageObjectUpdates
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.ShapePoint
import dev.mnote.core.model.UuidIdGenerator
import io.kotest.assertions.throwables.shouldThrow
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@Suppress("LargeClass")
class SqlDelightNotebookRepositoryTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-08T10:15:30Z"), ZoneOffset.UTC)

    @Test
    fun `creates a notebook and its first page in one operation`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1")
            )

            val created = repository.createNotebook(
                title = "  Calculus  ",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )

            assertEquals("Calculus", created.notebook.title)
            assertEquals("notebook-1", created.notebook.id.value)
            assertEquals("page-1", created.firstPage.id.value)
            assertEquals(0, created.firstPage.position)
            assertEquals(PageSpec.A4_PORTRAIT, created.firstPage.spec)
            assertEquals(PageTemplate.DOTTED, created.firstPage.background)
            assertTrue(created.firstPage.inkStrokes.isEmpty())

            val summary = repository.listNotebooks().single()
            assertEquals("Calculus", summary.title)

            val loaded = repository.getFirstPage(created.notebook.id)
            assertNotNull(loaded)
            assertEquals(created.firstPage.id, loaded.id)
        }
    }

    @Test
    fun `adds a page with the notebook setup and appends its position`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "page-2")
            )
            val created = repository.createNotebook(
                title = "Pages",
                spec = PageSpec.SLIDE_16_10,
                template = PageTemplate.DOTTED
            )

            val secondPage = repository.addPage(created.notebook.id)

            assertEquals(1, secondPage.position)
            assertEquals(created.notebook.pageSpec, secondPage.spec)
            assertEquals(PageTemplate.DOTTED, secondPage.background)
            assertTrue(secondPage.inkStrokes.isEmpty())
            assertEquals(listOf(0, 1), repository.listPageSummaries(created.notebook.id).map { it.position })
            assertEquals(2, repository.listPages(created.notebook.id).size)
        }
    }

    @Test
    fun `pages can be reordered without breaking positions`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "page-2", "page-3")
            )
            val created = repository.createNotebook(
                title = "Reorder",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            val page2 = repository.addPage(created.notebook.id)
            val page3 = repository.addPage(created.notebook.id)

            repository.movePage(page3.id, 0)

            assertEquals(
                listOf(page3.id, created.firstPage.id, page2.id),
                repository.listPageSummaries(created.notebook.id).map { it.id }
            )
            assertEquals(
                listOf(0, 1, 2),
                repository.listPageSummaries(created.notebook.id).map { it.position }
            )

            repository.movePage(page3.id, 10)

            assertEquals(
                listOf(created.firstPage.id, page2.id, page3.id),
                repository.listPageSummaries(created.notebook.id).map { it.id }
            )
        }
    }

    @Test
    fun `speaker notes are persisted per page`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1")
            )
            val created = repository.createNotebook(
                title = "Notes",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )

            repository.updatePageNotes(
                created.firstPage.id,
                "Introduce the theorem\nShow a worked example"
            )

            val reloaded = repository.getPage(created.firstPage.id)
            assertNotNull(reloaded)
            assertEquals(
                "Introduce the theorem\nShow a worked example",
                reloaded.notes
            )
        }
    }

    @Test
    fun `stroke inputs can be updated without changing identity`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1")
            )
            val created = repository.createNotebook(
                title = "Move",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            val saved = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(
                    NewInkStroke(
                        input = byteArrayOf(1, 2, 3),
                        brush = BrushSpec(sizePt = 4f)
                    )
                )
            ).single()

            repository.updateInkStrokes(
                created.firstPage.id,
                listOf(saved.copy(input = byteArrayOf(9, 8, 7)))
            )

            val reloaded = repository.getPage(created.firstPage.id)?.inkStrokes?.single()
            assertNotNull(reloaded)
            assertEquals(saved.id, reloaded.id)
            assertEquals(saved.z, reloaded.z)
            assertEquals(4f, reloaded.brush.sizePt)
            assertContentEquals(byteArrayOf(9, 8, 7), reloaded.input)
        }
    }

    @Test
    fun `deleted strokes can be restored with their identity and order`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "stroke-2")
            )
            val created = repository.createNotebook(
                title = "Undo",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            val saved = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(
                    NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()),
                    NewInkStroke(byteArrayOf(4, 5, 6), BrushSpec(sizePt = 4f))
                )
            )

            repository.deleteInkStrokes(
                created.firstPage.id,
                saved.map { it.id }.toSet()
            )
            assertTrue(repository.getPage(created.firstPage.id)?.inkStrokes.isNullOrEmpty())

            repository.restoreInkStrokes(created.firstPage.id, saved.reversed())

            val restored = repository.getPage(created.firstPage.id)?.inkStrokes.orEmpty()
            assertEquals(saved.map { it.id }, restored.map { it.id })
            assertEquals(listOf(0, 1), restored.map { it.z })
            assertContentEquals(saved[0].input, restored[0].input)
            assertEquals(4f, restored[1].brush.sizePt)
        }
    }

    @Test
    fun `notebook titles can be renamed`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1")
            )
            val created = repository.createNotebook(
                title = "Old title",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )

            repository.renameNotebook(created.notebook.id, "  New title  ")

            assertEquals("New title", repository.getNotebook(created.notebook.id)?.title)
            assertEquals("New title", repository.listNotebooks().single().title)
        }
    }

    @Test
    fun `duplicating a page inserts a copy after it with its items and notes`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "page-2",
                    "stroke-1",
                    "page-3",
                    "stroke-2"
                )
            )
            val created = repository.createNotebook(
                title = "Duplicate",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )
            val second = repository.addPage(created.notebook.id)
            repository.updatePageNotes(created.firstPage.id, "Copy these notes")
            repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            )

            val duplicate = repository.duplicatePage(created.firstPage.id)

            assertEquals(1, duplicate.position)
            assertEquals(created.firstPage.background, duplicate.background)
            assertEquals("Copy these notes", duplicate.notes)
            assertEquals(1, duplicate.inkStrokes.size)
            assertEquals(
                listOf(created.firstPage.id, duplicate.id, second.id),
                repository.listPageSummaries(created.notebook.id).map { it.id }
            )
            assertEquals(
                listOf(0, 1, 2),
                repository.listPageSummaries(created.notebook.id).map { it.position }
            )
            assertContentEquals(
                byteArrayOf(1, 2, 3),
                repository.getPage(duplicate.id)?.inkStrokes?.single()?.input
            )
        }
    }

    @Test
    fun `deleting a page renumbers the rest and protects the last page`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "page-2", "page-3")
            )
            val created = repository.createNotebook(
                title = "Delete pages",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            val second = repository.addPage(created.notebook.id)
            val third = repository.addPage(created.notebook.id)

            repository.deletePage(second.id)

            assertEquals(
                listOf(created.firstPage.id, third.id),
                repository.listPageSummaries(created.notebook.id).map { it.id }
            )
            assertEquals(
                listOf(0, 1),
                repository.listPageSummaries(created.notebook.id).map { it.position }
            )

            repository.deletePage(third.id)
            shouldThrow<IllegalStateException> {
                repository.deletePage(created.firstPage.id)
            }
        }
    }

    @Test
    fun `formula approval replaces ink and undo restores it`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "math-1")
            )
            val created = repository.createNotebook(
                "Formula",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val stroke = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            ).single()
            val block = NewMathBlock(
                x = 10f,
                y = 20f,
                width = 100f,
                height = 30f,
                latex = "x^2",
                svg = "<svg width=\"100\" height=\"30\"></svg>",
                svgWidth = 100f,
                svgHeight = 30f
            )

            val math = repository.replaceInkStrokesWithMath(
                created.firstPage.id,
                setOf(stroke.id),
                block
            )

            assertEquals("math-1", math.id.value)
            assertEquals(stroke.z, math.z)
            assertEquals(setOf(stroke.id), math.sourceIds)
            var page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(emptyList(), page.inkStrokes)
            assertEquals(1, page.hiddenInkStrokes.size)
            assertEquals(setOf(stroke.id), page.mathBlocks.single().sourceIds)

            repository.replaceMathBlockWithInk(created.firstPage.id, math.id, listOf(stroke))

            page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(1, page.inkStrokes.size)
            assertEquals(emptyList(), page.hiddenInkStrokes)
            assertEquals(emptyList(), page.mathBlocks)
        }
    }

    @Test
    fun `deleting a derived math block reveals its source ink`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "math-1")
            )
            val created = repository.createNotebook(
                "Formula",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val stroke = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            ).single()
            val math = repository.replaceInkStrokesWithMath(
                created.firstPage.id,
                setOf(stroke.id),
                NewMathBlock(
                    x = 10f,
                    y = 20f,
                    width = 100f,
                    height = 30f,
                    latex = "x^2",
                    svg = "<svg width=\"100\" height=\"30\"></svg>",
                    svgWidth = 100f,
                    svgHeight = 30f
                )
            )

            repository.deleteMathBlock(created.firstPage.id, math.id)

            val page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(1, page.inkStrokes.size)
            assertEquals(emptyList(), page.hiddenInkStrokes)
            assertEquals(emptyList(), page.mathBlocks)
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `derived math restore and delete with source round trip`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "math-1")
            )
            val created = repository.createNotebook(
                "Formula",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val stroke = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            ).single()
            val math = repository.replaceInkStrokesWithMath(
                created.firstPage.id,
                setOf(stroke.id),
                NewMathBlock(
                    x = 10f,
                    y = 20f,
                    width = 100f,
                    height = 30f,
                    latex = "x^2",
                    svg = "<svg width=\"100\" height=\"30\"></svg>",
                    svgWidth = 100f,
                    svgHeight = 30f
                )
            )

            repository.deleteMathBlock(created.firstPage.id, math.id)
            repository.restoreDerivedMathBlock(
                created.firstPage.id,
                math,
                listOf(stroke),
                insertSources = false
            )
            var page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(1, page.mathBlocks.size)
            assertEquals(emptyList(), page.inkStrokes)
            assertEquals(1, page.hiddenInkStrokes.size)

            repository.deleteDerivedMathWithSource(
                created.firstPage.id,
                math.id,
                setOf(stroke.id)
            )
            page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(emptyList(), page.mathBlocks)
            assertEquals(emptyList(), page.inkStrokes)
            assertEquals(emptyList(), page.hiddenInkStrokes)

            repository.restoreDerivedMathBlock(
                created.firstPage.id,
                math,
                listOf(stroke),
                insertSources = true
            )
            page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(1, page.mathBlocks.size)
            assertEquals(emptyList(), page.inkStrokes)
            assertEquals(1, page.hiddenInkStrokes.size)
            assertEquals(setOf(stroke.id), page.mathBlocks.single().sourceIds)
        }
    }

    @Test
    fun `math blocks can be added updated and deleted`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "math-1")
            )
            val created = repository.createNotebook(
                title = "Math",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )
            val draft = NewMathBlock(
                x = 10f,
                y = 20f,
                width = 120f,
                height = 60f,
                latex = "x^2",
                svg = "<svg width=\"120\" height=\"60\"></svg>",
                svgWidth = 120f,
                svgHeight = 60f
            )

            val saved = repository.appendMathBlock(created.firstPage.id, draft)
            assertEquals("math-1", saved.id.value)
            assertEquals(0, saved.z)
            assertEquals(1, repository.getPage(created.firstPage.id)?.mathBlocks?.size)

            repository.updateMathBlock(
                created.firstPage.id,
                saved.copy(x = 30f, y = 40f, latex = "x^3")
            )

            val updated = repository.getPage(created.firstPage.id)?.mathBlocks?.single()
            assertNotNull(updated)
            assertEquals(30f, updated.x)
            assertEquals("x^3", updated.latex)

            repository.deleteMathBlock(created.firstPage.id, saved.id)

            assertTrue(repository.getPage(created.firstPage.id)?.mathBlocks.isNullOrEmpty())
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `math kernel results persist provenance and remap source ids on import`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "math-1",
                    "math-2",
                    "import-notebook",
                    "import-page",
                    "import-math-1",
                    "import-math-2"
                )
            )
            val created = repository.createNotebook(
                title = "Kernel results",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            val source = repository.appendMathBlock(
                created.firstPage.id,
                NewMathBlock(10f, 20f, 100f, 30f, "x^2", "<svg/>", 100f, 30f)
            )
            val result = repository.appendMathBlock(
                created.firstPage.id,
                NewMathBlock(
                    x = 10f,
                    y = 70f,
                    width = 100f,
                    height = 30f,
                    latex = "2x",
                    svg = "<svg/>",
                    svgWidth = 100f,
                    svgHeight = 30f,
                    sourceMathId = source.id,
                    sourceRevision = source.latex,
                    kernelOperation = "DIFFERENTIATE"
                )
            )
            assertEquals(source.id, result.sourceMathId)
            val loaded = requireNotNull(repository.getPage(created.firstPage.id))
            val loadedResult = loaded.mathBlocks.first { it.id == result.id }
            assertEquals(source.id, loadedResult.sourceMathId)
            assertEquals("x^2", loadedResult.sourceRevision)
            assertEquals("DIFFERENTIATE", loadedResult.kernelOperation)

            val updated = loadedResult.copy(latex = "2*x", sourceRevision = "x^3")
            repository.updateMathBlock(created.firstPage.id, updated)
            val reloaded = requireNotNull(repository.getPage(created.firstPage.id))
                .mathBlocks.first { it.id == result.id }
            assertEquals("2*x", reloaded.latex)
            assertEquals("x^3", reloaded.sourceRevision)

            val importNotebook = Notebook(
                id = NotebookId("import-notebook"),
                title = "Import",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val importPage = loaded.copy(
                id = PageId("import-source"),
                notebookId = importNotebook.id,
                mathBlocks = listOf(source, updated)
            )
            val imported = repository.importNotebook(
                NotebookArchive(importNotebook, listOf(importPage))
            )
            val importedPage = requireNotNull(repository.getPage(imported.firstPage.id))
            val importedSource = importedPage.mathBlocks.single { it.latex == "x^2" }
            val importedResult = importedPage.mathBlocks.single { it.latex == "2*x" }
            assertEquals(importedSource.id, importedResult.sourceMathId)
            assertEquals("x^3", importedResult.sourceRevision)
            assertEquals("DIFFERENTIATE", importedResult.kernelOperation)
        }
    }

    @Test
    fun `geometry shapes can be deleted in a batch`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "shape-1",
                    "shape-2"
                )
            )
            val created = repository.createNotebook(
                title = "Geometry batch",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )
            val style = GeometryStyle(
                strokeColorArgb = 0xFF1A1A1A.toInt(),
                strokeWidthPt = 2f
            )
            val first = repository.appendGeometryShape(
                created.firstPage.id,
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f)),
                    style = style
                )
            )
            repository.appendGeometryShape(
                created.firstPage.id,
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(0f, 10f), ShapePoint(10f, 10f)),
                    style = style
                )
            )

            repository.deleteGeometryShapes(created.firstPage.id, setOf(first.id))

            assertEquals(1, repository.getPage(created.firstPage.id)?.shapes?.size)
        }
    }

    @Test
    fun `replacing ink and shapes updates both item families together`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = UuidIdGenerator()
            )
            val created = repository.createNotebook(
                title = "Atomic composite",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.GRID
            )
            val stroke = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            ).single()
            val shape = repository.appendGeometryShape(
                created.firstPage.id,
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f)),
                    style = GeometryStyle(
                        strokeColorArgb = 0xFF1A1A1A.toInt(),
                        strokeWidthPt = 2f
                    )
                )
            )
            val replacementStroke = stroke.copy(input = byteArrayOf(9, 9), z = 0)
            val replacementShape = shape.copy(z = 1)

            repository.replacePageInkAndShapes(
                created.firstPage.id,
                listOf(replacementStroke),
                listOf(replacementShape)
            )

            val page = repository.getPage(created.firstPage.id)
            assertNotNull(page)
            assertEquals(1, page.inkStrokes.size)
            assertContentEquals(byteArrayOf(9, 9), page.inkStrokes.single().input)
            assertEquals(1, page.shapes.size)
            assertEquals(shape.id, page.shapes.single().id)
        }
    }

    @Test
    fun `geometry shapes can be added updated and deleted`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "shape-1")
            )
            val created = repository.createNotebook(
                title = "Geometry",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.GRID
            )
            val draft = NewGeometryShape(
                kind = GeometryKind.RECTANGLE,
                points = listOf(ShapePoint(10f, 20f), ShapePoint(70f, 50f)),
                style = GeometryStyle(
                    strokeColorArgb = 0xFF1A1A1A.toInt(),
                    strokeWidthPt = 2f
                )
            )

            val saved = repository.appendGeometryShape(created.firstPage.id, draft)
            assertEquals("shape-1", saved.id.value)
            assertEquals(0, saved.z)
            assertEquals(1, repository.getPage(created.firstPage.id)?.shapes?.size)

            val row = testDb.database.mnoteQueries
                .selectPageItems(created.firstPage.id.value)
                .executeAsList()
                .single { it.kind == GEOMETRY_ITEM_KIND }
            assertEquals(10.0, row.minX)
            assertEquals(20.0, row.minY)
            assertEquals(70.0, row.maxX)
            assertEquals(50.0, row.maxY)

            repository.updateGeometryShape(
                created.firstPage.id,
                saved.copy(points = listOf(ShapePoint(30f, 40f), ShapePoint(90f, 70f)))
            )

            val updated = repository.getPage(created.firstPage.id)?.shapes?.single()
            assertNotNull(updated)
            assertEquals(30f, updated.points[0].x)
            assertEquals(90f, updated.points[1].x)

            repository.deleteGeometryShape(created.firstPage.id, saved.id)

            assertTrue(repository.getPage(created.firstPage.id)?.shapes.isNullOrEmpty())

            repository.restoreGeometryShapes(created.firstPage.id, listOf(saved))

            assertEquals(
                saved.id,
                repository.getPage(created.firstPage.id)?.shapes?.single()?.id
            )
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `replacing ink with a recognized shape removes the stroke and adds geometry`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "stroke-1",
                    "shape-1"
                )
            )
            val created = repository.createNotebook(
                title = "Recognition",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )
            val saved = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1), BrushSpec()))
            ).single()

            val shape = repository.replaceInkStrokesWithShape(
                created.firstPage.id,
                setOf(saved.id),
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(10f, 20f), ShapePoint(90f, 20f)),
                    style = GeometryStyle(
                        strokeColorArgb = 0xFF1A1A1A.toInt(),
                        strokeWidthPt = 2f
                    )
                )
            )

            val page = requireNotNull(repository.getPage(created.firstPage.id))
            assertTrue(page.inkStrokes.isEmpty())
            assertEquals("shape-1", shape.id.value)
            assertEquals(GeometryKind.LINE, page.shapes.single().kind)
            assertEquals(0, page.shapes.single().z)
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `importing a notebook archive assigns new ids and preserves content`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1", "page-1",
                    "stroke-1", "math-1", "shape-1",
                    "notebook-2", "page-2", "stroke-2", "math-2", "shape-2"
                )
            )
            val created = repository.createNotebook(
                title = "Archive",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.GRID
            )
            repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2), BrushSpec()))
            )
            repository.appendMathBlock(
                created.firstPage.id,
                NewMathBlock(
                    x = 10f,
                    y = 20f,
                    width = 100f,
                    height = 50f,
                    latex = "x^2",
                    svg = "<svg></svg>",
                    svgWidth = 100f,
                    svgHeight = 50f
                )
            )
            repository.appendGeometryShape(
                created.firstPage.id,
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(5f, 6f), ShapePoint(50f, 60f)),
                    style = GeometryStyle(
                        strokeColorArgb = 0xFF1565C0.toInt(),
                        strokeWidthPt = 2f
                    )
                )
            )
            repository.updatePageNotes(created.firstPage.id, "Notes")

            val archive = NotebookArchive(
                notebook = requireNotNull(repository.getNotebook(created.notebook.id)),
                pages = repository.listPages(created.notebook.id)
            )
            val imported = repository.importNotebook(archive)

            assertEquals("notebook-2", imported.notebook.id.value)
            assertEquals("Archive", imported.notebook.title)
            assertEquals(PageTemplate.GRID, imported.firstPage.background)
            assertEquals("Notes", imported.firstPage.notes)
            assertEquals("page-2", imported.firstPage.id.value)

            val importedPage = requireNotNull(repository.getPage(imported.firstPage.id))
            assertEquals("stroke-2", importedPage.inkStrokes.single().id.value)
            assertEquals("math-2", importedPage.mathBlocks.single().id.value)
            assertEquals("shape-2", importedPage.shapes.single().id.value)
            assertEquals("x^2", importedPage.mathBlocks.single().latex)
            assertEquals(GeometryKind.LINE, importedPage.shapes.single().kind)
            assertEquals(50f, importedPage.shapes.single().points.last().x)
            assertEquals(0, importedPage.inkStrokes.single().z)
            assertEquals(1, importedPage.mathBlocks.single().z)
            assertEquals(2, importedPage.shapes.single().z)
        }
    }

    @Test
    fun `importing an archive restores image blocks`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "image-1", "group-1")
            )
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "PDF import",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val page = dev.mnote.core.model.Page(
                id = dev.mnote.core.model.PageId("source-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = emptyList(),
                images = listOf(
                    ImageBlock(
                        id = dev.mnote.core.model.ItemId("source-image"),
                        z = 0,
                        x = 0f,
                        y = 0f,
                        width = 595f,
                        height = 842f,
                        png = png,
                        createdAt = clock.instant()
                    )
                ),
                groupIds = mapOf(
                    dev.mnote.core.model.ItemId("source-image") to "archive-group"
                )
            )

            val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))

            assertEquals("notebook-1", imported.notebook.id.value)
            val image = requireNotNull(repository.getPage(imported.firstPage.id))
                .images
                .single()
            assertEquals("image-1", image.id.value)
            assertEquals(595f, image.width)
            assertContentEquals(png, image.png)
            assertEquals(
                "archive-group",
                requireNotNull(repository.getPage(imported.firstPage.id)).groupIds[image.id]
            )
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `atomic mixed page object updates commit every kind together`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "ink-new",
                    "math-new",
                    "shape-new",
                    "image-new",
                    "plot-new"
                )
            )
            val now = clock.instant()
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Mixed",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = now,
                updatedAt = now
            )
            val ink = InkStroke(
                id = ItemId("ink-1"),
                z = 0,
                input = byteArrayOf(1, 2, 3),
                brush = BrushSpec(),
                createdAt = now
            )
            val math = dev.mnote.core.model.MathBlock(
                id = ItemId("math-1"),
                z = 1,
                x = 10f,
                y = 20f,
                width = 40f,
                height = 20f,
                latex = "x",
                svg = "<svg width=\"40\" height=\"20\"></svg>",
                svgWidth = 40f,
                svgHeight = 20f,
                createdAt = now
            )
            val image = ImageBlock(
                id = ItemId("image-1"),
                z = 2,
                x = 30f,
                y = 40f,
                width = 50f,
                height = 60f,
                png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
                createdAt = now
            )
            val shape = GeometryShape(
                id = ItemId("shape-1"),
                z = 3,
                kind = GeometryKind.RECTANGLE,
                points = listOf(ShapePoint(10f, 10f), ShapePoint(30f, 30f)),
                style = GeometryStyle(strokeColorArgb = 0xFF000000.toInt(), strokeWidthPt = 2f),
                createdAt = now
            )
            val plot = dev.mnote.core.model.PlotBlock(
                id = ItemId("plot-1"),
                z = 4,
                x = 50f,
                y = 60f,
                width = 100f,
                height = 80f,
                spec = dev.mnote.core.model.PlotSpec.Curve2D(
                    expressionLatex = "x",
                    xMin = 0.0,
                    xMax = 1.0,
                    series = listOf(
                        dev.mnote.core.model.PlotCurve2D(
                            "x",
                            listOf(
                                dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                                dev.mnote.core.model.PlotPoint2D(1.0, 1.0)
                            )
                        )
                    )
                ),
                style = dev.mnote.core.model.PlotStyle(),
                createdAt = now
            )
            val page = Page(
                id = PageId("source-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = listOf(ink),
                mathBlocks = listOf(math),
                images = listOf(image),
                shapes = listOf(shape),
                plots = listOf(plot)
            )
            val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
            val loaded = requireNotNull(repository.getPage(imported.firstPage.id))

            repository.updatePageObjects(
                loaded.id,
                PageObjectUpdates(
                    inkStrokes = loaded.inkStrokes.map { it.copy(input = byteArrayOf(9, 9)) },
                    mathBlocks = loaded.mathBlocks.map { it.copy(latex = "x^2") },
                    images = loaded.images.map { it.copy(x = 99f, rotationDegrees = 15f) },
                    shapes = loaded.shapes.map {
                        it.copy(points = listOf(ShapePoint(1f, 2f), ShapePoint(3f, 4f)))
                    },
                    plots = loaded.plots.map { it.copy(rotationDegrees = 30f) }
                )
            )

            val updated = requireNotNull(repository.getPage(loaded.id))
            assertContentEquals(byteArrayOf(9, 9), updated.inkStrokes.single().input)
            assertEquals("x^2", updated.mathBlocks.single().latex)
            assertEquals(99f, updated.images.single().x)
            assertEquals(15f, updated.images.single().rotationDegrees)
            assertEquals(3f, updated.shapes.single().points.last().x)
            assertEquals(30f, updated.plots.single().rotationDegrees)
        }
    }

    @Test
    fun `plot blocks round trip through the page`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "plot-1")
            )
            val created = repository.createNotebook(
                "Plots",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val plot = repository.appendPlotBlock(
                created.firstPage.id,
                dev.mnote.core.model.NewPlotBlock(
                    x = 10f,
                    y = 20f,
                    width = 200f,
                    height = 120f,
                    spec = dev.mnote.core.model.PlotSpec.Curve2D(
                        expressionLatex = "x^2",
                        xMin = 0.0,
                        xMax = 2.0,
                        series = listOf(
                            dev.mnote.core.model.PlotCurve2D(
                                label = "x^2",
                                points = listOf(
                                    dev.mnote.core.model.PlotPoint2D(0.0, 0.0),
                                    dev.mnote.core.model.PlotPoint2D(1.0, 1.0),
                                    dev.mnote.core.model.PlotPoint2D(2.0, 4.0)
                                )
                            )
                        )
                    )
                )
            )

            assertEquals(1, requireNotNull(repository.getPage(created.firstPage.id)).plots.size)
            assertEquals("x^2", plot.spec.expressionLatex)

            repository.updatePlotBlock(
                created.firstPage.id,
                plot.copy(rotationDegrees = 20f)
            )
            assertEquals(
                20f,
                requireNotNull(repository.getPage(created.firstPage.id))
                    .plots.single().rotationDegrees
            )

            repository.deletePlotBlock(created.firstPage.id, plot.id)
            assertEquals(emptyList(), requireNotNull(repository.getPage(created.firstPage.id)).plots)
            repository.restorePlotBlock(created.firstPage.id, plot.copy(rotationDegrees = 20f))
            assertEquals(
                20f,
                requireNotNull(repository.getPage(created.firstPage.id))
                    .plots.single().rotationDegrees
            )
        }
    }

    @Test
    fun `object metadata round trips through page items`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "math-1")
            )
            val created = repository.createNotebook(
                "Metadata",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val math = repository.appendMathBlock(
                created.firstPage.id,
                NewMathBlock(10f, 20f, 100f, 30f, "x", "<svg/>", 100f, 30f)
            )

            repository.updatePageObjectMetadata(
                created.firstPage.id,
                mapOf(
                    math.id to PageObjectMetadata(
                        locked = true,
                        hidden = true,
                        opacity = 0.4f
                    )
                )
            )

            val page = requireNotNull(repository.getPage(created.firstPage.id))
            assertEquals(setOf(math.id), page.lockedIds)
            assertEquals(setOf(math.id), page.hiddenIds)
            assertEquals(0.4f, page.opacities[math.id])
        }
    }

    @Test
    fun `maintaining assets migrates legacy inline images`() = runTest {
        inMemoryDatabase().use { testDb ->
            val assets = InMemoryImageAssetStore()
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1"),
                imageAssets = assets
            )
            val created = repository.createNotebook(
                "Legacy image",
                PageSpec.A4_PORTRAIT,
                PageTemplate.BLANK
            )
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
            val inline = ImageBlock(
                id = dev.mnote.core.model.ItemId("legacy-image"),
                z = 0,
                x = 1f,
                y = 2f,
                width = 30f,
                height = 40f,
                png = png,
                createdAt = clock.instant()
            )
            testDb.database.mnoteQueries.insertPageItem(
                inline.id.value,
                created.firstPage.id.value,
                0L,
                IMAGE_ITEM_KIND,
                ImagePayloadCodec.encode(inline),
                null,
                null,
                null,
                null,
                inline.createdAt.toEpochMilli()
            )

            repository.maintainImageAssets()

            assertEquals(1, assets.size)
            val page = requireNotNull(repository.getPage(created.firstPage.id))
            assertContentEquals(png, page.images.single().png)
            val stored = testDb.database.mnoteQueries
                .selectPageItemsByKind(IMAGE_ITEM_KIND)
                .executeAsOne()
            assertNotNull(ImagePayloadCodec.decode(stored.payload).asset)
        }
    }

    @Test
    fun `duplicate images share an asset and deletion removes it`() = runTest {
        inMemoryDatabase().use { testDb ->
            val assets = InMemoryImageAssetStore()
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "image-1", "image-2"),
                imageAssets = assets
            )
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Images",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val page = Page(
                id = PageId("source-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = emptyList(),
                images = listOf(
                    ImageBlock(
                        id = dev.mnote.core.model.ItemId("source-image-1"),
                        z = 0,
                        x = 0f,
                        y = 0f,
                        width = 100f,
                        height = 100f,
                        png = png,
                        createdAt = clock.instant()
                    ),
                    ImageBlock(
                        id = dev.mnote.core.model.ItemId("source-image-2"),
                        z = 1,
                        x = 100f,
                        y = 0f,
                        width = 100f,
                        height = 100f,
                        png = png,
                        createdAt = clock.instant()
                    )
                )
            )

            val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))

            assertEquals(1, assets.size)
            assertEquals(2, requireNotNull(repository.getPage(imported.firstPage.id)).images.size)
            repository.deleteNotebook(imported.notebook.id)
            assertEquals(0, assets.size)
            assertEquals(
                0,
                testDb.database.mnoteQueries.selectAllAssets().executeAsList().size
            )
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `importing derived math remaps source ink ids`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator(
                    "notebook-1",
                    "page-1",
                    "ink-1",
                    "math-1"
                )
            )
            val sourceStroke = InkStroke(
                id = ItemId("source-ink"),
                z = 0,
                input = byteArrayOf(1, 2, 3),
                brush = BrushSpec(),
                createdAt = clock.instant()
            )
            val sourceMath = MathBlock(
                id = ItemId("source-math"),
                z = 0,
                x = 0f,
                y = 0f,
                width = 100f,
                height = 30f,
                latex = "x^2",
                svg = "<svg width=\"100\" height=\"30\"></svg>",
                svgWidth = 100f,
                svgHeight = 30f,
                createdAt = clock.instant(),
                sourceIds = setOf(sourceStroke.id)
            )
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Derived",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val page = Page(
                id = PageId("source-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = emptyList(),
                hiddenInkStrokes = listOf(sourceStroke),
                mathBlocks = listOf(sourceMath)
            )

            val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
            val importedPage = requireNotNull(repository.getPage(imported.firstPage.id))

            val importedSource = importedPage.hiddenInkStrokes.single()
            assertEquals("ink-1", importedSource.id.value)
            assertEquals(setOf(importedSource.id), importedPage.mathBlocks.single().sourceIds)

            val movedBlock = importedPage.mathBlocks.single().copy(x = 50f, y = 60f)
            val movedSource = importedSource.copy(input = byteArrayOf(9, 9))
            repository.updateMathBlockWithSource(
                imported.firstPage.id,
                movedBlock,
                listOf(movedSource)
            )

            val movedPage = requireNotNull(repository.getPage(imported.firstPage.id))
            assertEquals(50f, movedPage.mathBlocks.single().x)
            assertContentEquals(byteArrayOf(9, 9), movedPage.hiddenInkStrokes.single().input)
            assertEquals(emptyList(), movedPage.inkStrokes)
        }
    }

    @Suppress("LongMethod")
    @Test
    fun `image transforms and deletion round trip`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "image-1", "group-1")
            )
            val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Image",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val page = Page(
                id = PageId("source-page"),
                notebookId = notebook.id,
                position = 0,
                spec = PageSpec.A4_PORTRAIT,
                background = PageTemplate.BLANK,
                notes = "",
                inkStrokes = emptyList(),
                images = listOf(
                    ImageBlock(
                        id = ItemId("source-image"),
                        z = 0,
                        x = 0f,
                        y = 0f,
                        width = 100f,
                        height = 100f,
                        png = png,
                        createdAt = clock.instant()
                    )
                )
            )
            val imported = repository.importNotebook(NotebookArchive(notebook, listOf(page)))
            val image = requireNotNull(repository.getPage(imported.firstPage.id)).images.single()

            repository.updateImageBlock(
                imported.firstPage.id,
                image.copy(
                    x = 20f,
                    y = 30f,
                    width = 120f,
                    height = 80f,
                    rotationDegrees = 25f
                )
            )
            var updated = requireNotNull(repository.getPage(imported.firstPage.id)).images.single()
            assertEquals(20f, updated.x)
            assertEquals(120f, updated.width)
            assertEquals(25f, updated.rotationDegrees)

            repository.deleteImageBlock(imported.firstPage.id, image.id)
            assertEquals(emptyList(), requireNotNull(repository.getPage(imported.firstPage.id)).images)

            repository.restoreImageBlock(imported.firstPage.id, updated)
            updated = requireNotNull(repository.getPage(imported.firstPage.id)).images.single()
            assertContentEquals(png, updated.png)

            val groupId = repository.groupPageItems(
                imported.firstPage.id,
                setOf(updated.id)
            )
            assertEquals(
                groupId,
                requireNotNull(repository.getPage(imported.firstPage.id)).groupIds[updated.id]
            )
            repository.updateItemGroups(imported.firstPage.id, mapOf(updated.id to null))
            assertNull(
                requireNotNull(repository.getPage(imported.firstPage.id)).groupIds[updated.id]
            )
        }
    }

    @Test
    fun `streaming import loads pages lazily inside one transaction`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "page-2")
            )
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Streamed",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
            val loads = mutableListOf<Int>()

            val imported = repository.importNotebook(notebook, pageCount = 2) { index ->
                loads += index
                Page(
                    id = PageId("source-page-$index"),
                    notebookId = notebook.id,
                    position = index,
                    spec = PageSpec.A4_PORTRAIT,
                    background = PageTemplate.BLANK,
                    notes = "Page $index",
                    inkStrokes = emptyList()
                )
            }

            assertEquals(listOf(0, 1), loads)
            assertEquals("notebook-1", imported.notebook.id.value)
            assertEquals(0, imported.firstPage.position)
            assertEquals(
                listOf(0, 1),
                repository.listPageSummaries(imported.notebook.id).map { it.position }
            )
        }
    }

    @Test
    fun `streaming import rolls back when a page cannot be loaded`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "page-2")
            )
            val notebook = Notebook(
                id = NotebookId("source-notebook"),
                title = "Broken",
                pageSpec = PageSpec.A4_PORTRAIT,
                defaultTemplate = PageTemplate.BLANK,
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )

            assertFailsWith<IllegalStateException> {
                repository.importNotebook(notebook, pageCount = 2) { index ->
                    check(index == 0) { "broken page" }
                    Page(
                        id = PageId("source-page-$index"),
                        notebookId = notebook.id,
                        position = index,
                        spec = PageSpec.A4_PORTRAIT,
                        background = PageTemplate.BLANK,
                        notes = "",
                        inkStrokes = emptyList()
                    )
                }
            }
            assertEquals(emptyList(), repository.listNotebooks())
        }
    }

    @Test
    fun `deleting strokes removes only the requested rows`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "stroke-2")
            )
            val created = repository.createNotebook(
                title = "Erase",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )
            val saved = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(
                    NewInkStroke(byteArrayOf(1), BrushSpec()),
                    NewInkStroke(byteArrayOf(2), BrushSpec())
                )
            )

            repository.deleteInkStrokes(created.firstPage.id, setOf(saved.first().id))

            val page = repository.getPage(created.firstPage.id)
            assertNotNull(page)
            assertEquals(1, page.inkStrokes.size)
            assertContentEquals(byteArrayOf(2), page.inkStrokes.single().input)
        }
    }

    @Test
    fun `blank titles are rejected`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(testDb.database, SequenceIdGenerator("notebook-1", "page-1"))

            shouldThrow<IllegalArgumentException> {
                repository.createNotebook(
                    title = "   ",
                    spec = PageSpec.A4_PORTRAIT,
                    template = PageTemplate.BLANK
                )
            }
        }
    }

    @Test
    fun `strokes are appended with increasing z-order and loaded in order`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1", "stroke-2")
            )
            val created = repository.createNotebook(
                title = "Geometry",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.GRID
            )

            val saved = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(
                    NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()),
                    NewInkStroke(byteArrayOf(4, 5, 6), BrushSpec(sizePt = 5f))
                )
            )

            assertEquals(listOf(0, 1), saved.map { it.z })

            val page = repository.getPage(created.firstPage.id)
            assertNotNull(page)
            assertEquals(listOf(0, 1), page.inkStrokes.map { it.z })
            assertContentEquals(byteArrayOf(1, 2, 3), page.inkStrokes[0].input)
            assertContentEquals(byteArrayOf(4, 5, 6), page.inkStrokes[1].input)
            assertEquals(5f, page.inkStrokes[1].brush.sizePt)
        }
    }

    @Test
    fun `deleting a notebook cascades to pages and strokes`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1")
            )
            val created = repository.createNotebook(
                title = "Delete me",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.BLANK
            )
            repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(9), BrushSpec()))
            )

            repository.deleteNotebook(created.notebook.id)

            assertTrue(repository.listNotebooks().isEmpty())
            assertNull(repository.getFirstPage(created.notebook.id))
            assertNull(repository.getPage(created.firstPage.id))
        }
    }

    @Test
    fun `file-backed database reloads strokes after the driver is reopened`(@TempDir tempDir: Path) = runTest {
        val databaseFile = tempDir.resolve("mnote.db")
        val notebookId: String
        val pageId: String

        fileDatabase(databaseFile, createSchema = true).use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = SequenceIdGenerator("notebook-1", "page-1", "stroke-1")
            )
            val created = repository.createNotebook(
                title = "Persisted",
                spec = PageSpec.SLIDE_16_9,
                template = PageTemplate.DOTTED
            )
            repository.appendInkStrokes(
                created.firstPage.id,
                listOf(
                    NewInkStroke(
                        input = byteArrayOf(7, 8, 9),
                        brush = BrushSpec(colorArgb = 0xFF00FF00.toInt())
                    )
                )
            )
            notebookId = created.notebook.id.value
            pageId = created.firstPage.id.value
        }

        fileDatabase(databaseFile, createSchema = false).use { reopenedDb ->
            val repository = repository(
                database = reopenedDb.database,
                ids = SequenceIdGenerator("unused")
            )

            val page = repository.getFirstPage(dev.mnote.core.model.NotebookId(notebookId))
            assertNotNull(page)
            assertEquals(pageId, page.id.value)
            assertEquals(1, page.inkStrokes.size)
            assertContentEquals(byteArrayOf(7, 8, 9), page.inkStrokes.single().input)
            assertEquals(0xFF00FF00.toInt(), page.inkStrokes.single().brush.colorArgb)
        }
    }

    @Test
    fun `concurrent batches are serialized and all strokes persist`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = UuidIdGenerator()
            )
            val created = repository.createNotebook(
                title = "Concurrent",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.DOTTED
            )

            coroutineScope {
                repeat(8) { index ->
                    launch {
                        repository.appendInkStrokes(
                            created.firstPage.id,
                            listOf(
                                NewInkStroke(
                                    input = byteArrayOf(index.toByte()),
                                    brush = BrushSpec()
                                )
                            )
                        )
                    }
                }
            }

            val page = repository.getPage(created.firstPage.id)
            assertNotNull(page)
            assertEquals(8, page.inkStrokes.size)
            assertEquals((0 until 8).toSet(), page.inkStrokes.map { it.z }.toSet())
        }
    }

    @Test
    fun `failed composite replacement rolls back the original page items`() = runTest {
        inMemoryDatabase().use { testDb ->
            val repository = repository(
                database = testDb.database,
                ids = UuidIdGenerator()
            )
            val created = repository.createNotebook(
                title = "Atomic rollback",
                spec = PageSpec.A4_PORTRAIT,
                template = PageTemplate.GRID
            )
            val originalStroke = repository.appendInkStrokes(
                created.firstPage.id,
                listOf(NewInkStroke(byteArrayOf(1, 2, 3), BrushSpec()))
            ).single()
            val originalShape = repository.appendGeometryShape(
                created.firstPage.id,
                NewGeometryShape(
                    kind = GeometryKind.LINE,
                    points = listOf(ShapePoint(0f, 0f), ShapePoint(10f, 0f)),
                    style = GeometryStyle(
                        strokeColorArgb = 0xFF1A1A1A.toInt(),
                        strokeWidthPt = 2f
                    )
                )
            )
            val replacementStroke = originalStroke.copy(input = byteArrayOf(9, 9))
            val replacementShape = originalShape.copy(z = 1)

            shouldThrow<Throwable> {
                repository.replacePageInkAndShapes(
                    created.firstPage.id,
                    listOf(replacementStroke),
                    listOf(replacementShape, replacementShape)
                )
            }

            val page = repository.getPage(created.firstPage.id)
            assertNotNull(page)
            assertEquals(1, page.inkStrokes.size)
            assertContentEquals(byteArrayOf(1, 2, 3), page.inkStrokes.single().input)
            assertEquals(1, page.shapes.size)
            assertEquals(originalShape.id, page.shapes.single().id)
            assertEquals(originalShape.z, page.shapes.single().z)
        }
    }

    private fun repository(
        database: MnoteDatabase,
        ids: IdGenerator,
        imageAssets: ImageAssetStore = InMemoryImageAssetStore()
    ): NotebookRepository = SqlDelightNotebookRepository(
        database = database,
        idGenerator = ids,
        clock = clock,
        dispatcher = Dispatchers.Unconfined,
        imageAssets = imageAssets
    )
}
