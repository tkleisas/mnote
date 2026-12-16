package dev.mnote.core.data

import dev.mnote.core.data.db.MnoteDatabase
import dev.mnote.core.data.db.Notebook as NotebookRow
import dev.mnote.core.data.db.Page as PageRow
import dev.mnote.core.data.db.PageItem as PageItemRow
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.IdGenerator
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.NewImageBlock
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NewMathBlock
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookArchive
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.NotebookSummary
import dev.mnote.core.model.NotebookWithFirstPage
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageObjectMetadata
import dev.mnote.core.model.PageObjectUpdates
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageSummary
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Suppress("LargeClass", "TooManyFunctions")
class SqlDelightNotebookRepository(
    private val database: MnoteDatabase,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val imageAssets: ImageAssetStore = InMemoryImageAssetStore()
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

    override suspend fun renameNotebook(id: NotebookId, title: String) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Notebook title must not be blank" }
        write {
            if (queries.selectNotebookById(id.value).executeAsOneOrNull() == null) {
                return@write
            }
            queries.updateNotebookTitle(cleanTitle, clock.instant().toEpochMilli(), id.value)
        }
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

    override suspend fun listPageSummaries(notebookId: NotebookId): List<PageSummary> = withContext(dispatcher) {
        queries.selectPagesForNotebook(notebookId.value)
            .executeAsList()
            .map { PageSummary(id = PageId(it.id), position = it.position.toInt()) }
    }

    override suspend fun listPages(notebookId: NotebookId): List<Page> = withContext(dispatcher) {
        queries.selectPagesForNotebook(notebookId.value)
            .executeAsList()
            .map { it.toDomain() }
    }

    override suspend fun addPage(notebookId: NotebookId): Page = write {
        val notebook = queries.selectNotebookById(notebookId.value).executeAsOneOrNull()
            ?: error("Notebook ${notebookId.value} does not exist")
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val pageId = PageId(idGenerator.newId())
        val position = queries.nextPagePosition(notebookId.value).executeAsOne().toInt()

        database.transaction {
            queries.insertPage(
                pageId.value,
                notebookId.value,
                position.toLong(),
                notebook.defaultPageWidth,
                notebook.defaultPageHeight,
                notebook.defaultTemplate,
                "",
                nowMillis,
                nowMillis
            )
            queries.touchNotebook(nowMillis, notebookId.value)
        }

        Page(
            id = pageId,
            notebookId = notebookId,
            position = position,
            spec = PageSpec(
                widthPt = notebook.defaultPageWidth.toFloat(),
                heightPt = notebook.defaultPageHeight.toFloat()
            ),
            background = PageTemplate.valueOf(notebook.defaultTemplate),
            notes = "",
            inkStrokes = emptyList()
        )
    }

    override suspend fun duplicatePage(pageId: PageId): Page = write {
        val source = queries.selectPageById(pageId.value).executeAsOneOrNull()
            ?: error("Page ${pageId.value} does not exist")
        val pages = queries.selectPagesForNotebook(source.notebookId).executeAsList()
        val sourceIndex = pages.indexOfFirst { it.id == pageId.value }
        check(sourceIndex >= 0) { "Page ${pageId.value} is not in its notebook" }
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val newPageId = PageId(idGenerator.newId())

        database.transaction {
            queries.offsetPagePositions(source.notebookId)
            pages.forEachIndexed { index, row ->
                val target = if (index <= sourceIndex) index else index + 1
                queries.updatePagePosition(target.toLong(), row.id)
            }
            queries.insertPage(
                newPageId.value,
                source.notebookId,
                (sourceIndex + 1).toLong(),
                source.width,
                source.height,
                source.background,
                source.notes,
                nowMillis,
                nowMillis
            )
            queries.selectPageItems(pageId.value).executeAsList().forEach { item ->
                queries.insertPageItem(
                    idGenerator.newId(),
                    newPageId.value,
                    item.z,
                    item.kind,
                    item.payload,
                    item.minX,
                    item.minY,
                    item.maxX,
                    item.maxY,
                    nowMillis
                )
            }
            queries.touchNotebook(nowMillis, source.notebookId)
        }

        queries.selectPageById(newPageId.value).executeAsOne().toDomain()
    }

    override suspend fun deletePage(pageId: PageId) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val pages = queries.selectPagesForNotebook(page.notebookId).executeAsList()
            check(pages.size > 1) { "Cannot delete the last page of a notebook" }

            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.deletePage(pageId.value)
                queries.offsetPagePositions(page.notebookId)
                pages.filterNot { it.id == pageId.value }
                    .forEachIndexed { index, row ->
                        queries.updatePagePosition(index.toLong(), row.id)
                    }
                queries.touchNotebook(now, page.notebookId)
            }
        }
        cleanupOrphanAssets()
    }

    override suspend fun movePage(pageId: PageId, newPosition: Int) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            val pages = queries.selectPagesForNotebook(page.notebookId).executeAsList()
            val currentPosition = pages.indexOfFirst { it.id == pageId.value }
            check(currentPosition >= 0) { "Page ${pageId.value} is not in its notebook" }
            val targetPosition = newPosition.coerceIn(0, pages.lastIndex)
            if (currentPosition == targetPosition) return@write

            val reordered = pages.toMutableList()
            reordered.add(targetPosition, reordered.removeAt(currentPosition))
            val now = clock.instant().toEpochMilli()

            database.transaction {
                queries.offsetPagePositions(page.notebookId)
                reordered.forEachIndexed { index, row ->
                    queries.updatePagePosition(index.toLong(), row.id)
                }
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteInkStrokes(pageId: PageId, strokeIds: Set<ItemId>) {
        if (strokeIds.isEmpty()) return

        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                strokeIds.forEach { strokeId ->
                    queries.deletePageItem(pageId.value, strokeId.value)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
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

    override suspend fun appendMathBlock(pageId: PageId, block: NewMathBlock): MathBlock = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        var z = 0

        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            z = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                MATH_ITEM_KIND,
                MathPayloadCodec.encode(block),
                block.x.toDouble(),
                block.y.toDouble(),
                (block.x + block.width).toDouble(),
                (block.y + block.height).toDouble(),
                nowMillis
            )
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }

        MathBlock(
            id = id,
            z = z,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            createdAt = now,
            sourceIds = block.sourceIds,
            rotationDegrees = block.rotationDegrees,
            sourceMathId = block.sourceMathId,
            sourceRevision = block.sourceRevision,
            kernelOperation = block.kernelOperation
        )
    }

    override suspend fun updateMathBlockWithSource(pageId: PageId, block: MathBlock, sourceStrokes: List<InkStroke>) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.updatePageItem(
                    MathPayloadCodec.encode(block),
                    block.x.toDouble(),
                    block.y.toDouble(),
                    (block.x + block.width).toDouble(),
                    (block.y + block.height).toDouble(),
                    pageId.value,
                    block.id.value
                )
                sourceStrokes.forEach { stroke ->
                    queries.updatePageItemPayload(
                        InkPayloadCodec.encode(
                            NewInkStroke(input = stroke.input, brush = stroke.brush)
                        ),
                        pageId.value,
                        stroke.id.value
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun updateMathBlock(pageId: PageId, block: MathBlock) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.updatePageItem(
                    MathPayloadCodec.encode(block),
                    block.x.toDouble(),
                    block.y.toDouble(),
                    (block.x + block.width).toDouble(),
                    (block.y + block.height).toDouble(),
                    pageId.value,
                    block.id.value
                )
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteMathBlock(pageId: PageId, blockId: ItemId) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val block = queries.selectPageItems(pageId.value).executeAsList()
                .firstOrNull { it.id == blockId.value }
            val sourceIds = block?.sourceIds.orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
            database.transaction {
                queries.deletePageItem(pageId.value, blockId.value)
                sourceIds.forEach { sourceId ->
                    queries.updatePageItemVisibility(1, pageId.value, sourceId)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun restoreDerivedMathBlock(
        pageId: PageId,
        block: MathBlock,
        sourceStrokes: List<InkStroke>,
        insertSources: Boolean
    ) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val existingIds = queries.selectPageItems(pageId.value).executeAsList()
                .map { it.id }
                .toSet()
            database.transaction {
                sourceStrokes.forEach { stroke ->
                    if (insertSources && stroke.id.value !in existingIds) {
                        queries.insertPageItem(
                            stroke.id.value,
                            pageId.value,
                            stroke.z.toLong(),
                            INK_ITEM_KIND,
                            InkPayloadCodec.encode(
                                NewInkStroke(input = stroke.input, brush = stroke.brush)
                            ),
                            null,
                            null,
                            null,
                            null,
                            stroke.createdAt.toEpochMilli()
                        )
                    }
                    queries.updatePageItemVisibility(0, pageId.value, stroke.id.value)
                }
                if (block.id.value !in existingIds) {
                    queries.insertPageItem(
                        block.id.value,
                        pageId.value,
                        block.z.toLong(),
                        MATH_ITEM_KIND,
                        MathPayloadCodec.encode(block),
                        block.x.toDouble(),
                        block.y.toDouble(),
                        (block.x + block.width).toDouble(),
                        (block.y + block.height).toDouble(),
                        block.createdAt.toEpochMilli()
                    )
                    if (block.sourceIds.isNotEmpty()) {
                        queries.updatePageItemSourceIds(
                            block.sourceIds.joinToString(",") { it.value },
                            pageId.value,
                            block.id.value
                        )
                    }
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteDerivedMathWithSource(pageId: PageId, blockId: ItemId, sourceIds: Set<ItemId>) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.deletePageItem(pageId.value, blockId.value)
                sourceIds.forEach { sourceId ->
                    queries.deletePageItem(pageId.value, sourceId.value)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun replaceInkStrokesWithMath(
        pageId: PageId,
        strokeIds: Set<ItemId>,
        block: NewMathBlock
    ): MathBlock = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        var z = 0
        val sourceIdValues = strokeIds.map { it.value }.toSet()
        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            val items = queries.selectPageItems(pageId.value).executeAsList()
                .filter { it.id in sourceIdValues && it.kind == INK_ITEM_KIND }
            require(items.isNotEmpty()) { "No ink strokes were found for this formula" }
            z = items.maxOf { it.z.toInt() }
            items.forEach {
                queries.updatePageItemVisibility(0, pageId.value, it.id)
            }
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                MATH_ITEM_KIND,
                MathPayloadCodec.encode(block),
                block.x.toDouble(),
                block.y.toDouble(),
                (block.x + block.width).toDouble(),
                (block.y + block.height).toDouble(),
                nowMillis
            )
            if (sourceIdValues.isNotEmpty()) {
                queries.updatePageItemSourceIds(
                    sourceIdValues.joinToString(","),
                    pageId.value,
                    id.value
                )
            }
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }
        MathBlock(
            id = id,
            z = z,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            createdAt = now,
            sourceIds = strokeIds,
            rotationDegrees = block.rotationDegrees,
            sourceMathId = block.sourceMathId,
            sourceRevision = block.sourceRevision,
            kernelOperation = block.kernelOperation
        )
    }

    override suspend fun replaceMathBlockWithInk(pageId: PageId, blockId: ItemId, strokes: List<InkStroke>) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val existing = queries.selectPageItems(pageId.value).executeAsList()
                .map { it.id }
                .toSet()
            database.transaction {
                queries.deletePageItem(pageId.value, blockId.value)
                strokes.forEach { stroke ->
                    if (stroke.id.value in existing) {
                        queries.updatePageItemVisibility(1, pageId.value, stroke.id.value)
                    } else {
                        queries.insertPageItem(
                            stroke.id.value,
                            pageId.value,
                            stroke.z.toLong(),
                            INK_ITEM_KIND,
                            InkPayloadCodec.encode(
                                NewInkStroke(input = stroke.input, brush = stroke.brush)
                            ),
                            null,
                            null,
                            null,
                            null,
                            stroke.createdAt.toEpochMilli()
                        )
                    }
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun appendGeometryShape(pageId: PageId, shape: NewGeometryShape): GeometryShape = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        var z = 0
        val bounds = GeometryMath.bounds(shape.kind, shape.points, shape.text)

        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            z = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                GEOMETRY_ITEM_KIND,
                GeometryPayloadCodec.encode(shape),
                bounds.left.toDouble(),
                bounds.top.toDouble(),
                bounds.right.toDouble(),
                bounds.bottom.toDouble(),
                nowMillis
            )
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }

        GeometryShape(
            id = id,
            z = z,
            kind = shape.kind,
            points = shape.points,
            style = shape.style,
            text = shape.text,
            createdAt = now
        )
    }

    override suspend fun updateGeometryShape(pageId: PageId, shape: GeometryShape) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val bounds = GeometryMath.bounds(shape)
            database.transaction {
                queries.updatePageItem(
                    GeometryPayloadCodec.encode(shape),
                    bounds.left.toDouble(),
                    bounds.top.toDouble(),
                    bounds.right.toDouble(),
                    bounds.bottom.toDouble(),
                    pageId.value,
                    shape.id.value
                )
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun appendImageBlock(pageId: PageId, image: NewImageBlock): ImageBlock = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        val asset = storeImage(image.png, nowMillis)
        var z = 0
        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            z = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                IMAGE_ITEM_KIND,
                ImagePayloadCodec.encode(image, asset),
                image.x.toDouble(),
                image.y.toDouble(),
                (image.x + image.width).toDouble(),
                (image.y + image.height).toDouble(),
                nowMillis
            )
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }
        ImageBlock(
            id = id,
            z = z,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            png = image.png,
            createdAt = now,
            rotationDegrees = image.rotationDegrees
        )
    }

    override suspend fun updateImageBlock(pageId: PageId, image: ImageBlock) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val asset = storeImage(image.png, image.createdAt.toEpochMilli())
            database.transaction {
                queries.updatePageItem(
                    ImagePayloadCodec.encode(image, asset),
                    image.x.toDouble(),
                    image.y.toDouble(),
                    (image.x + image.width).toDouble(),
                    (image.y + image.height).toDouble(),
                    pageId.value,
                    image.id.value
                )
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteImageBlock(pageId: PageId, imageId: ItemId) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.deletePageItem(pageId.value, imageId.value)
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
        cleanupOrphanAssets()
    }

    override suspend fun restoreImageBlock(pageId: PageId, image: ImageBlock) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val asset = storeImage(image.png, image.createdAt.toEpochMilli())
            database.transaction {
                queries.insertPageItem(
                    image.id.value,
                    pageId.value,
                    image.z.toLong(),
                    IMAGE_ITEM_KIND,
                    ImagePayloadCodec.encode(image, asset),
                    image.x.toDouble(),
                    image.y.toDouble(),
                    (image.x + image.width).toDouble(),
                    (image.y + image.height).toDouble(),
                    image.createdAt.toEpochMilli()
                )
                queries.touchPage(clock.instant().toEpochMilli(), pageId.value)
                queries.touchNotebook(clock.instant().toEpochMilli(), page.notebookId)
            }
        }
    }

    override suspend fun groupPageItems(pageId: PageId, itemIds: Set<ItemId>): String {
        if (itemIds.isEmpty()) error("Cannot create an empty group")
        val groupId = idGenerator.newId()
        updateItemGroups(pageId, itemIds.associateWith { groupId })
        return groupId
    }

    override suspend fun updatePageObjectMetadata(pageId: PageId, metadata: Map<ItemId, PageObjectMetadata>) {
        if (metadata.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                metadata.forEach { (itemId, meta) ->
                    queries.updatePageItemMetadata(
                        if (meta.locked) 1L else 0L,
                        if (meta.hidden) 1L else 0L,
                        meta.opacity.toDouble(),
                        pageId.value,
                        itemId.value
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    @Suppress("LongMethod")
    override suspend fun updatePageObjects(pageId: PageId, updates: PageObjectUpdates) {
        if (updates.isEmpty) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            val imageAssets = updates.images.associate { image ->
                image.id to storeImage(image.png, image.createdAt.toEpochMilli())
            }
            database.transaction {
                (updates.inkStrokes + updates.sourceStrokes).forEach { stroke ->
                    queries.updatePageItemPayload(
                        InkPayloadCodec.encode(
                            NewInkStroke(input = stroke.input, brush = stroke.brush)
                        ),
                        pageId.value,
                        stroke.id.value
                    )
                }
                updates.mathBlocks.forEach { block ->
                    queries.updatePageItem(
                        MathPayloadCodec.encode(block),
                        block.x.toDouble(),
                        block.y.toDouble(),
                        (block.x + block.width).toDouble(),
                        (block.y + block.height).toDouble(),
                        pageId.value,
                        block.id.value
                    )
                }
                updates.images.forEach { image ->
                    queries.updatePageItem(
                        ImagePayloadCodec.encode(image, imageAssets.getValue(image.id)),
                        image.x.toDouble(),
                        image.y.toDouble(),
                        (image.x + image.width).toDouble(),
                        (image.y + image.height).toDouble(),
                        pageId.value,
                        image.id.value
                    )
                }
                updates.shapes.forEach { shape ->
                    val bounds = GeometryMath.bounds(shape)
                    queries.updatePageItem(
                        GeometryPayloadCodec.encode(shape),
                        bounds.left.toDouble(),
                        bounds.top.toDouble(),
                        bounds.right.toDouble(),
                        bounds.bottom.toDouble(),
                        pageId.value,
                        shape.id.value
                    )
                }
                updates.plots.forEach { plot ->
                    queries.updatePageItem(
                        PlotPayloadCodec.encode(plot),
                        plot.x.toDouble(),
                        plot.y.toDouble(),
                        (plot.x + plot.width).toDouble(),
                        (plot.y + plot.height).toDouble(),
                        pageId.value,
                        plot.id.value
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun updatePageItemZ(pageId: PageId, zByItem: Map<ItemId, Int>) {
        if (zByItem.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                zByItem.forEach { (itemId, z) ->
                    queries.updatePageItemZ(z.toLong(), pageId.value, itemId.value)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun updateItemGroups(pageId: PageId, groups: Map<ItemId, String?>) {
        if (groups.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                groups.forEach { (itemId, groupId) ->
                    queries.updatePageItemGroup(groupId, pageId.value, itemId.value)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun appendPlotBlock(pageId: PageId, plot: NewPlotBlock): PlotBlock = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        var z = 0
        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            z = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                PLOT_ITEM_KIND,
                PlotPayloadCodec.encode(plot),
                plot.x.toDouble(),
                plot.y.toDouble(),
                (plot.x + plot.width).toDouble(),
                (plot.y + plot.height).toDouble(),
                nowMillis
            )
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }
        PlotBlock(
            id = id,
            z = z,
            x = plot.x,
            y = plot.y,
            width = plot.width,
            height = plot.height,
            spec = plot.spec,
            style = plot.style,
            createdAt = now,
            sourceMathId = plot.sourceMathId,
            sourceRevision = plot.sourceRevision
        )
    }

    override suspend fun updatePlotBlock(pageId: PageId, plot: PlotBlock) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.updatePageItem(
                    PlotPayloadCodec.encode(plot),
                    plot.x.toDouble(),
                    plot.y.toDouble(),
                    (plot.x + plot.width).toDouble(),
                    (plot.y + plot.height).toDouble(),
                    pageId.value,
                    plot.id.value
                )
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deletePlotBlock(pageId: PageId, plotId: ItemId) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.deletePageItem(pageId.value, plotId.value)
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun restorePlotBlock(pageId: PageId, plot: PlotBlock) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            database.transaction {
                queries.insertPageItem(
                    plot.id.value,
                    pageId.value,
                    plot.z.toLong(),
                    PLOT_ITEM_KIND,
                    PlotPayloadCodec.encode(plot),
                    plot.x.toDouble(),
                    plot.y.toDouble(),
                    (plot.x + plot.width).toDouble(),
                    (plot.y + plot.height).toDouble(),
                    plot.createdAt.toEpochMilli()
                )
                queries.touchPage(clock.instant().toEpochMilli(), pageId.value)
                queries.touchNotebook(clock.instant().toEpochMilli(), page.notebookId)
            }
        }
    }

    override suspend fun deleteGeometryShape(pageId: PageId, shapeId: ItemId) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.deletePageItem(pageId.value, shapeId.value)
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteGeometryShapes(pageId: PageId, shapeIds: Set<ItemId>) {
        if (shapeIds.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                shapeIds.forEach { shapeId ->
                    queries.deletePageItem(pageId.value, shapeId.value)
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun restoreGeometryShapes(pageId: PageId, shapes: List<GeometryShape>) {
        if (shapes.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                shapes.forEach { shape ->
                    val bounds = GeometryMath.bounds(shape)
                    queries.insertPageItem(
                        shape.id.value,
                        pageId.value,
                        shape.z.toLong(),
                        GEOMETRY_ITEM_KIND,
                        GeometryPayloadCodec.encode(shape),
                        bounds.left.toDouble(),
                        bounds.top.toDouble(),
                        bounds.right.toDouble(),
                        bounds.bottom.toDouble(),
                        shape.createdAt.toEpochMilli()
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun replacePageInkAndShapes(
        pageId: PageId,
        inkStrokes: List<InkStroke>,
        shapes: List<GeometryShape>
    ) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.selectPageItems(pageId.value).executeAsList().forEach { item ->
                    if (item.kind == INK_ITEM_KIND || item.kind == GEOMETRY_ITEM_KIND) {
                        queries.deletePageItem(pageId.value, item.id)
                    }
                }
                inkStrokes.forEach { stroke ->
                    queries.insertPageItem(
                        stroke.id.value,
                        pageId.value,
                        stroke.z.toLong(),
                        INK_ITEM_KIND,
                        InkPayloadCodec.encode(
                            NewInkStroke(input = stroke.input, brush = stroke.brush)
                        ),
                        null,
                        null,
                        null,
                        null,
                        stroke.createdAt.toEpochMilli()
                    )
                }
                shapes.forEach { shape ->
                    val bounds = GeometryMath.bounds(shape)
                    queries.insertPageItem(
                        shape.id.value,
                        pageId.value,
                        shape.z.toLong(),
                        GEOMETRY_ITEM_KIND,
                        GeometryPayloadCodec.encode(shape),
                        bounds.left.toDouble(),
                        bounds.top.toDouble(),
                        bounds.right.toDouble(),
                        bounds.bottom.toDouble(),
                        shape.createdAt.toEpochMilli()
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun replaceInkStrokesWithShape(
        pageId: PageId,
        strokeIds: Set<ItemId>,
        shape: NewGeometryShape
    ): GeometryShape = write {
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val id = ItemId(idGenerator.newId())
        var z = 0
        val bounds = GeometryMath.bounds(shape.kind, shape.points, shape.text)
        database.transaction {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull()
                ?: error("Page ${pageId.value} does not exist")
            strokeIds.forEach { strokeId ->
                queries.deletePageItem(pageId.value, strokeId.value)
            }
            z = queries.nextPageItemZ(pageId.value).executeAsOne().toInt()
            queries.insertPageItem(
                id.value,
                pageId.value,
                z.toLong(),
                GEOMETRY_ITEM_KIND,
                GeometryPayloadCodec.encode(shape),
                bounds.left.toDouble(),
                bounds.top.toDouble(),
                bounds.right.toDouble(),
                bounds.bottom.toDouble(),
                nowMillis
            )
            queries.touchPage(nowMillis, pageId.value)
            queries.touchNotebook(nowMillis, page.notebookId)
        }
        GeometryShape(
            id = id,
            z = z,
            kind = shape.kind,
            points = shape.points,
            style = shape.style,
            text = shape.text,
            createdAt = now,
            rotationDegrees = shape.rotationDegrees
        )
    }

    override suspend fun importNotebook(archive: NotebookArchive): NotebookWithFirstPage {
        val pages = archive.pages.sortedBy { it.position }
        return importNotebook(archive.notebook, pages.size) { pages[it] }
    }

    override suspend fun importNotebook(
        notebook: Notebook,
        pageCount: Int,
        loadPage: (Int) -> Page
    ): NotebookWithFirstPage = write {
        require(pageCount > 0) { "A notebook must contain at least one page" }
        val title = notebook.title.trim()
        require(title.isNotEmpty()) { "Imported notebook title must not be blank" }
        val now = clock.instant()
        val nowMillis = now.toEpochMilli()
        val notebookId = NotebookId(idGenerator.newId())
        val createdNotebook = Notebook(
            id = notebookId,
            title = title,
            pageSpec = notebook.pageSpec,
            defaultTemplate = notebook.defaultTemplate,
            createdAt = now,
            updatedAt = now
        )
        var firstPage: Page? = null

        database.transaction {
            queries.insertNotebook(
                notebookId.value,
                title,
                nowMillis,
                nowMillis,
                notebook.pageSpec.widthPt.toDouble(),
                notebook.pageSpec.heightPt.toDouble(),
                notebook.defaultTemplate.name
            )
            repeat(pageCount) { index ->
                val page = insertImportedPage(
                    notebookId = notebookId,
                    position = index,
                    sourcePage = loadPage(index),
                    nowMillis = nowMillis
                )
                if (index == 0) firstPage = page
            }
        }

        NotebookWithFirstPage(
            notebook = createdNotebook,
            firstPage = firstPage ?: error("The imported notebook has no pages")
        )
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private fun insertImportedPage(notebookId: NotebookId, position: Int, sourcePage: Page, nowMillis: Long): Page {
        val pageId = PageId(idGenerator.newId())
        queries.insertPage(
            pageId.value,
            notebookId.value,
            position.toLong(),
            sourcePage.spec.widthPt.toDouble(),
            sourcePage.spec.heightPt.toDouble(),
            sourcePage.background.name,
            sourcePage.notes,
            nowMillis,
            nowMillis
        )
        val visibleInk = importInk(pageId, sourcePage)
        val hiddenInk = importHiddenInk(pageId, sourcePage)
        val sourceMap = visibleInk + hiddenInk
        val importedMath = importMath(pageId, sourcePage, sourceMap)
        val mathIdMap = sourcePage.mathBlocks.zip(importedMath).associate { (old, new) -> old.id to new.id }
        val importedShapes = importShapes(pageId, sourcePage)
        val importedImages = importImages(pageId, sourcePage)
        val importedPlots = importPlots(pageId, sourcePage, mathIdMap)
        val groupMap = buildMap {
            sourcePage.inkStrokes.forEach { source ->
                visibleInk[source.id]?.let { put(source.id, it.id) }
            }
            sourcePage.mathBlocks.forEachIndexed { index, source ->
                importedMath.getOrNull(index)?.let { put(source.id, it.id) }
            }
            sourcePage.shapes.forEachIndexed { index, source ->
                importedShapes.getOrNull(index)?.let { put(source.id, it.id) }
            }
            sourcePage.images.forEachIndexed { index, source ->
                importedImages.getOrNull(index)?.let { put(source.id, it.id) }
            }
            sourcePage.plots.forEachIndexed { index, source ->
                importedPlots.getOrNull(index)?.let { put(source.id, it.id) }
            }
        }
        val importedGroupIds = sourcePage.groupIds.mapNotNull { (sourceId, groupId) ->
            groupMap[sourceId]?.let { it to groupId }
        }.toMap()
        val importedLockedIds = sourcePage.lockedIds.mapNotNull { groupMap[it] }.toSet()
        val importedHiddenIds = sourcePage.hiddenIds.mapNotNull { groupMap[it] }.toSet()
        val importedOpacities = sourcePage.opacities.mapNotNull { (sourceId, opacity) ->
            groupMap[sourceId]?.let { it to opacity }
        }.toMap()
        (importedLockedIds + importedHiddenIds + importedOpacities.keys).forEach { itemId ->
            queries.updatePageItemMetadata(
                if (itemId in importedLockedIds) 1L else 0L,
                if (itemId in importedHiddenIds) 1L else 0L,
                (importedOpacities[itemId] ?: 1f).toDouble(),
                pageId.value,
                itemId.value
            )
        }
        importedGroupIds.entries
            .groupBy({ it.value }, { it.key })
            .forEach { (groupId, members) ->
                members.forEach { member ->
                    queries.updatePageItemGroup(groupId, pageId.value, member.value)
                }
            }
        return Page(
            id = pageId,
            notebookId = notebookId,
            position = position,
            spec = sourcePage.spec,
            background = sourcePage.background,
            notes = sourcePage.notes,
            inkStrokes = visibleInk.values.toList(),
            mathBlocks = importedMath,
            shapes = importedShapes,
            images = importedImages,
            plots = importedPlots,
            hiddenInkStrokes = hiddenInk.values.toList(),
            groupIds = importedGroupIds,
            lockedIds = importedLockedIds,
            hiddenIds = importedHiddenIds,
            opacities = importedOpacities
        )
    }

    private fun importInk(pageId: PageId, sourcePage: Page): Map<ItemId, InkStroke> =
        sourcePage.inkStrokes.associate { stroke ->
            val imported = stroke.copy(id = ItemId(idGenerator.newId()))
            queries.insertPageItem(
                imported.id.value,
                pageId.value,
                imported.z.toLong(),
                INK_ITEM_KIND,
                InkPayloadCodec.encode(
                    NewInkStroke(input = imported.input, brush = imported.brush)
                ),
                null,
                null,
                null,
                null,
                imported.createdAt.toEpochMilli()
            )
            stroke.id to imported
        }

    private fun importHiddenInk(pageId: PageId, sourcePage: Page): Map<ItemId, InkStroke> =
        sourcePage.hiddenInkStrokes.associate { stroke ->
            val imported = stroke.copy(id = ItemId(idGenerator.newId()))
            queries.insertPageItem(
                imported.id.value,
                pageId.value,
                imported.z.toLong(),
                INK_ITEM_KIND,
                InkPayloadCodec.encode(
                    NewInkStroke(input = imported.input, brush = imported.brush)
                ),
                null,
                null,
                null,
                null,
                imported.createdAt.toEpochMilli()
            )
            queries.updatePageItemVisibility(0, pageId.value, imported.id.value)
            stroke.id to imported
        }

    private fun importMath(pageId: PageId, sourcePage: Page, sourceMap: Map<ItemId, InkStroke>): List<MathBlock> {
        val mathIdMap = sourcePage.mathBlocks.associate { it.id to ItemId(idGenerator.newId()) }
        return sourcePage.mathBlocks.map { block ->
            val imported = block.copy(
                id = mathIdMap.getValue(block.id),
                sourceIds = block.sourceIds.mapNotNull { sourceMap[it]?.id }.toSet(),
                sourceMathId = block.sourceMathId?.let { mathIdMap[it] }
            )
            queries.insertPageItem(
                imported.id.value,
                pageId.value,
                imported.z.toLong(),
                MATH_ITEM_KIND,
                MathPayloadCodec.encode(imported),
                imported.x.toDouble(),
                imported.y.toDouble(),
                (imported.x + imported.width).toDouble(),
                (imported.y + imported.height).toDouble(),
                imported.createdAt.toEpochMilli()
            )
            if (imported.sourceIds.isNotEmpty()) {
                queries.updatePageItemSourceIds(
                    imported.sourceIds.joinToString(",") { it.value },
                    pageId.value,
                    imported.id.value
                )
            }
            imported
        }
    }

    private fun importPlots(pageId: PageId, sourcePage: Page, mathIdMap: Map<ItemId, ItemId>): List<PlotBlock> =
        sourcePage.plots.map { plot ->
            val imported = plot.copy(
                id = ItemId(idGenerator.newId()),
                sourceMathId = plot.sourceMathId?.let { mathIdMap[it] }
            )
            queries.insertPageItem(
                imported.id.value,
                pageId.value,
                imported.z.toLong(),
                PLOT_ITEM_KIND,
                PlotPayloadCodec.encode(imported),
                imported.x.toDouble(),
                imported.y.toDouble(),
                (imported.x + imported.width).toDouble(),
                (imported.y + imported.height).toDouble(),
                imported.createdAt.toEpochMilli()
            )
            imported
        }

    private fun importShapes(pageId: PageId, sourcePage: Page): List<GeometryShape> = sourcePage.shapes.map { shape ->
        val imported = shape.copy(id = ItemId(idGenerator.newId()))
        val bounds = GeometryMath.bounds(imported)
        queries.insertPageItem(
            imported.id.value,
            pageId.value,
            imported.z.toLong(),
            GEOMETRY_ITEM_KIND,
            GeometryPayloadCodec.encode(imported),
            bounds.left.toDouble(),
            bounds.top.toDouble(),
            bounds.right.toDouble(),
            bounds.bottom.toDouble(),
            imported.createdAt.toEpochMilli()
        )
        imported
    }

    private fun importImages(pageId: PageId, sourcePage: Page): List<ImageBlock> = sourcePage.images.map { image ->
        val imported = image.copy(id = ItemId(idGenerator.newId()))
        val asset = storeImage(image.png, imported.createdAt.toEpochMilli())
        queries.insertPageItem(
            imported.id.value,
            pageId.value,
            imported.z.toLong(),
            IMAGE_ITEM_KIND,
            ImagePayloadCodec.encode(imported, asset),
            imported.x.toDouble(),
            imported.y.toDouble(),
            (imported.x + imported.width).toDouble(),
            (imported.y + imported.height).toDouble(),
            imported.createdAt.toEpochMilli()
        )
        imported
    }

    override suspend fun updatePageNotes(pageId: PageId, notes: String) {
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                queries.updatePageNotes(notes, now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun restoreInkStrokes(pageId: PageId, strokes: List<InkStroke>) {
        if (strokes.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                strokes.forEach { stroke ->
                    queries.insertPageItem(
                        stroke.id.value,
                        pageId.value,
                        stroke.z.toLong(),
                        INK_ITEM_KIND,
                        InkPayloadCodec.encode(
                            NewInkStroke(input = stroke.input, brush = stroke.brush)
                        ),
                        null,
                        null,
                        null,
                        null,
                        stroke.createdAt.toEpochMilli()
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun updateInkStrokes(pageId: PageId, strokes: List<InkStroke>) {
        if (strokes.isEmpty()) return
        write {
            val page = queries.selectPageById(pageId.value).executeAsOneOrNull() ?: return@write
            val now = clock.instant().toEpochMilli()
            database.transaction {
                strokes.forEach { stroke ->
                    queries.updatePageItemPayload(
                        InkPayloadCodec.encode(
                            NewInkStroke(input = stroke.input, brush = stroke.brush)
                        ),
                        pageId.value,
                        stroke.id.value
                    )
                }
                queries.touchPage(now, pageId.value)
                queries.touchNotebook(now, page.notebookId)
            }
        }
    }

    override suspend fun deleteNotebook(id: NotebookId) {
        write {
            queries.deleteNotebook(id.value)
        }
        cleanupOrphanAssets()
    }

    override suspend fun maintainImageAssets() {
        write {
            queries.selectPageItemsByKind(IMAGE_ITEM_KIND).executeAsList().forEach { item ->
                val decoded = ImagePayloadCodec.decode(item.payload)
                val png = decoded.png ?: return@forEach
                val asset = storeImage(png, item.createdAt)
                queries.updatePageItemPayload(
                    ImagePayloadCodec.encode(decoded.toNewImageBlock(), asset),
                    item.pageId,
                    item.id
                )
            }
        }
        cleanupOrphanAssets()
    }

    private fun storeImage(png: ByteArray, createdAt: Long): String {
        val hash = sha256(png)
        imageAssets.write(hash, png)
        queries.insertAsset(
            hash,
            hash,
            "image/png",
            png.size.toLong(),
            imageAssets.relativePath(hash),
            createdAt
        )
        return hash
    }

    private suspend fun cleanupOrphanAssets() = write {
        val referenced = queries.selectPageItemsByKind(IMAGE_ITEM_KIND)
            .executeAsList()
            .mapNotNull { ImagePayloadCodec.decode(it.payload).asset }
            .toSet()
        val known = queries.selectAllAssets().executeAsList()
        known.filter { it.sha256 !in referenced }.forEach { asset ->
            imageAssets.delete(asset.sha256)
            queries.deleteAsset(asset.sha256)
        }
        known.map { it.sha256 }
            .filter { it in referenced }
            .toSet()
            .let { retained ->
                imageAssets.list()
                    .filterNot { it in retained }
                    .forEach(imageAssets::delete)
            }
    }

    private suspend fun <T> write(block: () -> T): T = writeMutex.withLock {
        withContext(dispatcher) {
            block()
        }
    }

    private fun PageRow.toDomain(): Page = toDomain(queries.selectPageItems(id).executeAsList(), imageAssets)
}
