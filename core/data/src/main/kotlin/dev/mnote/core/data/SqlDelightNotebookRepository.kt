package dev.mnote.core.data

import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.data.db.Notebook as NotebookRow
import dev.mnote.core.data.db.Page as PageRow
import dev.mnote.core.data.db.PageItem as PageItemRow
import dev.mnote.core.model.IdGenerator
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import dev.mnote.core.model.NotebookWithFirstPage
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SqlDelightNotebookRepository(
    private val database: MnoteDatabase,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : NotebookRepository {
    private val queries
        get() = database.mnoteQueries
    private val writeMutex = Mutex()

    override suspend fun createNotebook(title: String, spec: PageSpec, template: PageTemplate): NotebookWithFirstPage =
        write {
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "Notebook title must not be blank" }

            val now = clock.instant()
            val notebookId = NotebookId(idGenerator.newId())
            val pageId = PageId(idGenerator.newId())
            val nowMillis = now.toEpochMilli()

            database.transaction {
                queries.insertNotebook(
                    notebookId.value,
                    cleanTitle,
                    nowMillis,
                    nowMillis,
                    spec.widthPt.toDouble(),
                    spec.heightPt.toDouble(),
                    template.name
                )
                queries.insertPage(
                    pageId.value,
                    notebookId.value,
                    0L,
                    spec.widthPt.toDouble(),
                    spec.heightPt.toDouble(),
                    template.name,
                    "",
                    nowMillis,
                    nowMillis
                )
            }

            NotebookWithFirstPage(
                notebook = Notebook(
                    id = notebookId,
                    title = cleanTitle,
                    pageSpec = spec,
                    defaultTemplate = template,
                    createdAt = now,
                    updatedAt = now
                ),
                firstPage = Page(
                    id = pageId,
                    notebookId = notebookId,
                    position = 0,
                    spec = spec,
                    background = template,
                    notes = "",
                    inkStrokes = emptyList()
                )
            )
        }

    override suspend fun listNotebooks(): List<NotebookSummary> = withContext(dispatcher) {
        queries.selectAllNotebooks()
            .executeAsList()
            .map { it.toSummary() }
    }

    override suspend fun getNotebook(id: NotebookId): Notebook? = withContext(dispatcher) {
        queries.selectNotebookById(id.value).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun getPage(id: PageId): Page? = withContext(dispatcher) {
        queries.selectPageById(id.value).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun getFirstPage(notebookId: NotebookId): Page? = withContext(dispatcher) {
        queries.selectPagesForNotebook(notebookId.value)
            .executeAsList()
            .firstOrNull()
            ?.toDomain()
    }

    override suspend fun appendInkStrokes(pageId: PageId, strokes: List<NewInkStroke>): List<InkStroke> {
        if (strokes.isEmpty()) return emptyList()

        return write {
            val now = clock.instant()
            val nowMillis = now.toEpochMilli()
            val saved = mutableListOf<InkStroke>()

            database.transaction {
                val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                    ?: error("Page ${pageId.value} does not exist")
                val firstZ = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()

                strokes.forEachIndexed { index, stroke ->
                    val id = ItemId(idGenerator.newId())
                    val z = firstZ + index
                    queries.insertPageItem(
                        id.value,
                        pageId.value,
                        z.toLong(),
                        INK_ITEM_KIND,
                        InkPayloadCodec.encode(stroke),
                        null,
                        null,
                        null,
                        null,
                        nowMillis
                    )
                    saved += InkStroke(
                        id = id,
                        z = z,
                        input = stroke.input,
                        brush = stroke.brush,
                        createdAt = now
                    )
                }

                queries.touchPage(nowMillis, pageId.value)
                queries.touchNotebook(nowMillis, page.notebookId)
            }

            saved
        }
    }

    override suspend fun deleteNotebook(id: NotebookId) {
        write {
            queries.deleteNotebook(id.value)
        }
    }

    private suspend fun <T> write(block: () -> T): T = writeMutex.withLock {
        withContext(dispatcher) {
            block()
        }
    }

    private fun NotebookRow.toDomain(): Notebook = Notebook(
        id = NotebookId(id),
        title = title,
        pageSpec = PageSpec(defaultPageWidth.toFloat(), defaultPageHeight.toFloat()),
        defaultTemplate = PageTemplate.valueOf(defaultTemplate),
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt)
    )

    private fun NotebookRow.toSummary(): NotebookSummary = NotebookSummary(
        id = NotebookId(id),
        title = title,
        updatedAt = Instant.ofEpochMilli(updatedAt)
    )

    private fun PageRow.toDomain(): Page {
        val items = queries.selectPageItems(id).executeAsList()
        val strokes = items.map { item ->
            check(item.kind == INK_ITEM_KIND) {
                "Unsupported page item kind: ${item.kind}"
            }
            item.toInkStroke()
        }
        return Page(
            id = PageId(id),
            notebookId = NotebookId(notebookId),
            position = position.toInt(),
            spec = PageSpec(width.toFloat(), height.toFloat()),
            background = PageTemplate.valueOf(background),
            notes = notes,
            inkStrokes = strokes
        )
    }

    private fun PageItemRow.toInkStroke(): InkStroke {
        val decoded = InkPayloadCodec.decode(payload)
        return InkStroke(
            id = ItemId(id),
            z = z.toInt(),
            input = decoded.input,
            brush = decoded.brush,
            createdAt = Instant.ofEpochMilli(createdAt)
        )
    }
}
