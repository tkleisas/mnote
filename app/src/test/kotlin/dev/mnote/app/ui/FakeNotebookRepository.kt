package dev.mnote.app.ui

import dev.mnote.core.model.GeometryShape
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
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageSummary
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import java.time.Instant

class FakeNotebookRepository : NotebookRepository {
    private val notebooks = mutableListOf<Notebook>()
    private val pages = mutableMapOf<PageId, Page>()
    private val strokes = mutableMapOf<PageId, MutableList<InkStroke>>()
    private val hiddenStrokes = mutableMapOf<PageId, MutableList<InkStroke>>()
    private val mathBlocks = mutableMapOf<PageId, MutableList<MathBlock>>()
    private val shapes = mutableMapOf<PageId, MutableList<GeometryShape>>()
    private val images = mutableMapOf<PageId, MutableList<ImageBlock>>()
    private val plots = mutableMapOf<PageId, MutableList<PlotBlock>>()
    private val groupIds = mutableMapOf<PageId, MutableMap<ItemId, String>>()
    private val lockedIds = mutableMapOf<PageId, MutableSet<ItemId>>()
    private val hiddenIds = mutableMapOf<PageId, MutableSet<ItemId>>()
    private val opacities = mutableMapOf<PageId, MutableMap<ItemId, Float>>()
    private var nextId = 0

    var failNextLoad = false
    var failNextCreate = false
    var failNextAppend = false
    var failNextDelete = false
    var lastCreated: NotebookWithFirstPage? = null
    var appendInkGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var deleteInkGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var getNotebookGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var getPageGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var gatedPageId: PageId? = null
    var addPageGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var deletePageGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    var duplicatePageGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    override suspend fun createNotebook(title: String, spec: PageSpec, template: PageTemplate): NotebookWithFirstPage {
        if (failNextCreate) {
            failNextCreate = false
            error("create failed")
        }

        val now = Instant.parse("2026-12-08T10:00:00Z")
        val notebook = Notebook(
            id = NotebookId(id("notebook")),
            title = title.trim(),
            pageSpec = spec,
            defaultTemplate = template,
            createdAt = now,
            updatedAt = now
        )
        val page = Page(
            id = PageId(id("page")),
            notebookId = notebook.id,
            position = 0,
            spec = spec,
            background = template,
            notes = "",
            inkStrokes = emptyList()
        )
        notebooks += notebook
        pages[page.id] = page
        return NotebookWithFirstPage(notebook, page).also { lastCreated = it }
    }

    override suspend fun listNotebooks(): List<NotebookSummary> {
        if (failNextLoad) {
            failNextLoad = false
            error("load failed")
        }
        return notebooks.map {
            NotebookSummary(id = it.id, title = it.title, updatedAt = it.updatedAt)
        }
    }

    override suspend fun getNotebook(id: NotebookId): Notebook? {
        getNotebookGate?.await()
        return notebooks.firstOrNull { it.id == id }
    }

    override suspend fun renameNotebook(id: NotebookId, title: String) {
        val index = notebooks.indexOfFirst { it.id == id }
        if (index >= 0) {
            notebooks[index] = notebooks[index].copy(title = title.trim())
        }
    }

    override suspend fun getPage(id: PageId): Page? {
        if (gatedPageId == null || gatedPageId == id) {
            getPageGate?.await()
        }
        return pages[id]?.withItems()
    }

    override suspend fun getFirstPage(notebookId: NotebookId): Page? = pagesFor(notebookId).firstOrNull()

    override suspend fun listPageSummaries(notebookId: NotebookId): List<PageSummary> =
        pagesFor(notebookId).map { PageSummary(id = it.id, position = it.position) }

    override suspend fun listPages(notebookId: NotebookId): List<Page> = pagesFor(notebookId)

    override suspend fun addPage(notebookId: NotebookId): Page {
        addPageGate?.await()
        val notebook = notebooks.firstOrNull { it.id == notebookId }
            ?: error("Notebook $notebookId does not exist")
        val nextPosition = pages.values
            .filter { it.notebookId == notebookId }
            .maxOfOrNull { it.position }
            ?.plus(1) ?: 0
        val page = Page(
            id = PageId(id("page")),
            notebookId = notebookId,
            position = nextPosition,
            spec = notebook.pageSpec,
            background = notebook.defaultTemplate,
            notes = "",
            inkStrokes = emptyList()
        )
        pages[page.id] = page
        return page
    }

    override suspend fun duplicatePage(pageId: PageId): Page {
        duplicatePageGate?.await()
        val source = pages[pageId] ?: error("Page $pageId does not exist")
        val ordered = pagesFor(source.notebookId).toList()
        val sourceIndex = ordered.indexOfFirst { it.id == pageId }
        check(sourceIndex >= 0) { "Page $pageId is not in its notebook" }

        val duplicate = source.copy(
            id = PageId(id("page")),
            position = sourceIndex + 1
        )
        ordered.drop(sourceIndex + 1).forEach { page ->
            pages[page.id] = page.copy(position = page.position + 1)
        }
        pages[duplicate.id] = duplicate
        strokes[duplicate.id] = strokes[pageId].orEmpty().map { stroke ->
            stroke.copy(id = ItemId(id("stroke")))
        }.toMutableList()
        hiddenStrokes[duplicate.id] = hiddenStrokes[pageId].orEmpty().map { stroke ->
            stroke.copy(id = ItemId(id("stroke")))
        }.toMutableList()
        mathBlocks[duplicate.id] = mathBlocks[pageId].orEmpty().map { block ->
            block.copy(id = ItemId(id("math")))
        }.toMutableList()
        shapes[duplicate.id] = shapes[pageId].orEmpty().map { shape ->
            shape.copy(id = ItemId(id("shape")))
        }.toMutableList()
        images[duplicate.id] = images[pageId].orEmpty().map { image ->
            image.copy(id = ItemId(id("image")))
        }.toMutableList()
        plots[duplicate.id] = plots[pageId].orEmpty().map { plot ->
            plot.copy(id = ItemId(id("plot")))
        }.toMutableList()
        groupIds[duplicate.id] = mutableMapOf()
        lockedIds[duplicate.id] = mutableSetOf()
        hiddenIds[duplicate.id] = mutableSetOf()
        opacities[duplicate.id] = mutableMapOf()
        return duplicate
    }

    override suspend fun deletePage(pageId: PageId) {
        deletePageGate?.await()
        val page = pages[pageId] ?: return
        val ordered = pagesFor(page.notebookId)
        check(ordered.size > 1) { "Cannot delete the last page of a notebook" }
        pages.remove(pageId)
        strokes.remove(pageId)
        hiddenStrokes.remove(pageId)
        mathBlocks.remove(pageId)
        shapes.remove(pageId)
        images.remove(pageId)
        plots.remove(pageId)
        groupIds.remove(pageId)
        lockedIds.remove(pageId)
        hiddenIds.remove(pageId)
        opacities.remove(pageId)
        ordered.filterNot { it.id == pageId }.forEachIndexed { index, item ->
            pages[item.id] = item.copy(position = index)
        }
    }

    override suspend fun movePage(pageId: PageId, newPosition: Int) {
        val page = pages[pageId] ?: error("Page $pageId does not exist")
        val reordered = pagesFor(page.notebookId).toMutableList()
        val current = reordered.indexOfFirst { it.id == pageId }
        val target = newPosition.coerceIn(0, reordered.lastIndex)
        reordered.add(target, reordered.removeAt(current))
        reordered.forEachIndexed { index, item ->
            pages[item.id] = item.copy(position = index)
        }
    }

    override suspend fun appendInkStrokes(pageId: PageId, strokes: List<NewInkStroke>): List<InkStroke> {
        appendInkGate?.await()
        if (failNextAppend) {
            failNextAppend = false
            error("append failed")
        }
        val pageStrokes = this.strokes.getOrPut(pageId) { mutableListOf() }
        return strokes.map { stroke ->
            InkStroke(
                id = ItemId(id("stroke")),
                z = pageStrokes.size,
                input = stroke.input,
                brush = stroke.brush,
                createdAt = Instant.parse("2026-12-08T10:01:00Z")
            ).also { pageStrokes += it }
        }
    }

    override suspend fun restoreInkStrokes(pageId: PageId, strokes: List<InkStroke>) {
        if (strokes.isEmpty()) return
        val pageStrokes = this.strokes.getOrPut(pageId) { mutableListOf() }
        pageStrokes.removeAll { existing -> strokes.any { it.id == existing.id } }
        pageStrokes += strokes
        pageStrokes.sortBy { it.z }
    }

    override suspend fun updateInkStrokes(pageId: PageId, strokes: List<InkStroke>) {
        val pageStrokes = this.strokes[pageId] ?: return
        val updated = strokes.associateBy { it.id }
        pageStrokes.replaceAll { updated[it.id] ?: it }
    }

    override suspend fun deleteInkStrokes(pageId: PageId, strokeIds: Set<ItemId>) {
        deleteInkGate?.await()
        val pageStrokes = strokes[pageId] ?: return
        pageStrokes.removeAll { it.id in strokeIds }
    }

    override suspend fun appendMathBlock(pageId: PageId, block: NewMathBlock): MathBlock {
        val page = pages[pageId] ?: error("Page $pageId does not exist")
        val saved = MathBlock(
            id = ItemId(id("math")),
            z = strokes[pageId].orEmpty().size + mathBlocks[pageId].orEmpty().size,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            createdAt = Instant.parse("2026-12-08T10:02:00Z"),
            sourceIds = block.sourceIds,
            rotationDegrees = block.rotationDegrees,
            sourceMathId = block.sourceMathId,
            sourceRevision = block.sourceRevision,
            kernelOperation = block.kernelOperation
        )
        mathBlocks.getOrPut(page.id) { mutableListOf() } += saved
        return saved
    }

    override suspend fun updateMathBlock(pageId: PageId, block: MathBlock) {
        val list = mathBlocks[pageId] ?: return
        val index = list.indexOfFirst { it.id == block.id }
        if (index >= 0) {
            list[index] = block
        }
    }

    override suspend fun updateMathBlockWithSource(pageId: PageId, block: MathBlock, sourceStrokes: List<InkStroke>) {
        updateMathBlock(pageId, block)
        val sources = sourceStrokes.associateBy { it.id }
        listOf(
            strokes[pageId],
            hiddenStrokes[pageId]
        ).forEach { list ->
            list?.replaceAll { stroke -> sources[stroke.id] ?: stroke }
        }
    }

    override suspend fun deleteMathBlock(pageId: PageId, blockId: ItemId) {
        val block = mathBlocks[pageId]?.firstOrNull { it.id == blockId }
        mathBlocks[pageId]?.removeAll { it.id == blockId }
        if (block != null && block.sourceIds.isNotEmpty()) {
            revealSources(pageId, block.sourceIds)
        }
    }

    override suspend fun restoreDerivedMathBlock(
        pageId: PageId,
        block: MathBlock,
        sourceStrokes: List<InkStroke>,
        insertSources: Boolean
    ) {
        val list = mathBlocks.getOrPut(pageId) { mutableListOf() }
        list.removeAll { it.id == block.id }
        list += block
        list.sortBy { it.z }
        if (insertSources || sourceStrokes.isNotEmpty()) {
            hideSources(pageId, sourceStrokes)
        }
    }

    override suspend fun deleteDerivedMathWithSource(pageId: PageId, blockId: ItemId, sourceIds: Set<ItemId>) {
        mathBlocks[pageId]?.removeAll { it.id == blockId }
        strokes[pageId]?.removeAll { it.id in sourceIds }
        hiddenStrokes[pageId]?.removeAll { it.id in sourceIds }
    }

    override suspend fun replaceInkStrokesWithMath(
        pageId: PageId,
        strokeIds: Set<ItemId>,
        block: NewMathBlock
    ): MathBlock {
        val page = pages[pageId] ?: error("Page $pageId does not exist")
        val visible = strokes.getOrPut(pageId) { mutableListOf() }
        val sources = visible.filter { it.id in strokeIds }
        visible.removeAll { it.id in strokeIds }
        hideSources(pageId, sources)
        val saved = MathBlock(
            id = ItemId(id("math")),
            z = sources.maxOfOrNull { it.z } ?: 0,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            createdAt = Instant.parse("2026-12-08T10:02:00Z"),
            sourceIds = strokeIds
        )
        mathBlocks.getOrPut(page.id) { mutableListOf() } += saved
        return saved
    }

    override suspend fun replaceMathBlockWithInk(pageId: PageId, blockId: ItemId, strokes: List<InkStroke>) {
        mathBlocks[pageId]?.removeAll { it.id == blockId }
        revealSources(pageId, strokes.map { it.id }.toSet())
    }

    private fun hideSources(pageId: PageId, sources: List<InkStroke>) {
        if (sources.isEmpty()) return
        val visible = strokes.getOrPut(pageId) { mutableListOf() }
        val hidden = hiddenStrokes.getOrPut(pageId) { mutableListOf() }
        val ids = sources.map { it.id }.toSet()
        visible.removeAll { it.id in ids }
        hidden.removeAll { it.id in ids }
        hidden += sources
        hidden.sortBy { it.z }
    }

    private fun revealSources(pageId: PageId, sourceIds: Set<ItemId>) {
        if (sourceIds.isEmpty()) return
        val hidden = hiddenStrokes[pageId] ?: return
        val revealed = hidden.filter { it.id in sourceIds }
        hidden.removeAll { it.id in sourceIds }
        val visible = strokes.getOrPut(pageId) { mutableListOf() }
        visible.removeAll { it.id in sourceIds }
        visible += revealed
        visible.sortBy { it.z }
    }

    override suspend fun appendGeometryShape(pageId: PageId, shape: NewGeometryShape): GeometryShape {
        val page = pages[pageId] ?: error("Page $pageId does not exist")
        val saved = GeometryShape(
            id = ItemId(id("shape")),
            z = strokes[pageId].orEmpty().size +
                mathBlocks[pageId].orEmpty().size +
                shapes[pageId].orEmpty().size,
            kind = shape.kind,
            points = shape.points,
            style = shape.style,
            text = shape.text,
            createdAt = Instant.parse("2026-12-08T10:03:00Z")
        )
        shapes.getOrPut(page.id) { mutableListOf() } += saved
        return saved
    }

    override suspend fun updateGeometryShape(pageId: PageId, shape: GeometryShape) {
        val list = shapes[pageId] ?: return
        val index = list.indexOfFirst { it.id == shape.id }
        if (index >= 0) {
            list[index] = shape
        }
    }

    override suspend fun deleteGeometryShape(pageId: PageId, shapeId: ItemId) {
        shapes[pageId]?.removeAll { it.id == shapeId }
    }

    override suspend fun replaceInkStrokesWithShape(
        pageId: PageId,
        strokeIds: Set<ItemId>,
        shape: NewGeometryShape
    ): GeometryShape {
        strokes[pageId]?.removeAll { it.id in strokeIds }
        val saved = GeometryShape(
            id = ItemId(id("shape")),
            z = strokes[pageId].orEmpty().size +
                mathBlocks[pageId].orEmpty().size +
                shapes[pageId].orEmpty().size,
            kind = shape.kind,
            points = shape.points,
            style = shape.style,
            text = shape.text,
            createdAt = Instant.parse("2026-12-08T10:03:00Z"),
            rotationDegrees = shape.rotationDegrees
        )
        shapes.getOrPut(pageId) { mutableListOf() } += saved
        return saved
    }

    override suspend fun appendPlotBlock(pageId: PageId, plot: NewPlotBlock): PlotBlock {
        val list = plots.getOrPut(pageId) { mutableListOf() }
        val saved = PlotBlock(
            id = ItemId(id("plot")),
            z = list.size,
            x = plot.x,
            y = plot.y,
            width = plot.width,
            height = plot.height,
            spec = plot.spec,
            style = plot.style,
            createdAt = Instant.parse("2026-12-08T10:04:00Z"),
            sourceMathId = plot.sourceMathId,
            sourceRevision = plot.sourceRevision
        )
        list += saved
        return saved
    }

    override suspend fun updatePlotBlock(pageId: PageId, plot: PlotBlock) {
        val list = plots[pageId] ?: return
        val index = list.indexOfFirst { it.id == plot.id }
        if (index >= 0) list[index] = plot
    }

    override suspend fun deletePlotBlock(pageId: PageId, plotId: ItemId) {
        plots[pageId]?.removeAll { it.id == plotId }
    }

    override suspend fun restorePlotBlock(pageId: PageId, plot: PlotBlock) {
        val list = plots.getOrPut(pageId) { mutableListOf() }
        list.removeAll { it.id == plot.id }
        list += plot
        list.sortBy { it.z }
    }

    override suspend fun updatePageObjectMetadata(
        pageId: PageId,
        metadata: Map<ItemId, dev.mnote.core.model.PageObjectMetadata>
    ) {
        val locked = lockedIds.getOrPut(pageId) { mutableSetOf() }
        val hidden = hiddenIds.getOrPut(pageId) { mutableSetOf() }
        val opacity = opacities.getOrPut(pageId) { mutableMapOf() }
        metadata.forEach { (id, meta) ->
            if (meta.locked) locked += id else locked -= id
            if (meta.hidden) hidden += id else hidden -= id
            if (meta.opacity < 1f) opacity[id] = meta.opacity else opacity.remove(id)
        }
    }

    override suspend fun appendImageBlock(pageId: PageId, image: NewImageBlock): ImageBlock {
        val list = images.getOrPut(pageId) { mutableListOf() }
        val saved = ImageBlock(
            id = ItemId(id("image")),
            z = strokes[pageId].orEmpty().size + mathBlocks[pageId].orEmpty().size +
                shapes[pageId].orEmpty().size + list.size,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            png = image.png,
            createdAt = Instant.parse("2026-12-08T10:05:00Z"),
            rotationDegrees = image.rotationDegrees
        )
        list += saved
        return saved
    }

    override suspend fun groupPageItems(pageId: PageId, itemIds: Set<ItemId>): String {
        val groupId = id("group")
        updateItemGroups(pageId, itemIds.associateWith { groupId })
        return groupId
    }

    override suspend fun updatePageObjects(pageId: PageId, updates: dev.mnote.core.model.PageObjectUpdates) {
        updateInkStrokes(pageId, updates.inkStrokes)
        updates.mathBlocks.forEach { block ->
            val list = mathBlocks[pageId] ?: return@forEach
            val index = list.indexOfFirst { it.id == block.id }
            if (index >= 0) list[index] = block
        }
        updates.images.forEach { image ->
            val list = images[pageId] ?: return@forEach
            val index = list.indexOfFirst { it.id == image.id }
            if (index >= 0) list[index] = image
        }
        updates.shapes.forEach { shape ->
            val list = shapes[pageId] ?: return@forEach
            val index = list.indexOfFirst { it.id == shape.id }
            if (index >= 0) list[index] = shape
        }
        updates.plots.forEach { plot ->
            val list = plots[pageId] ?: return@forEach
            val index = list.indexOfFirst { it.id == plot.id }
            if (index >= 0) list[index] = plot
        }
    }

    override suspend fun updatePageItemZ(pageId: PageId, zByItem: Map<ItemId, Int>) {
        val page = pages[pageId] ?: return
        fun update(stroke: InkStroke) = stroke.copy(z = zByItem[stroke.id] ?: stroke.z)
        fun updateMath(block: MathBlock) = block.copy(z = zByItem[block.id] ?: block.z)
        fun updateShape(shape: GeometryShape) = shape.copy(z = zByItem[shape.id] ?: shape.z)
        fun updateImage(image: ImageBlock) = image.copy(z = zByItem[image.id] ?: image.z)
        fun updatePlot(plot: PlotBlock) = plot.copy(z = zByItem[plot.id] ?: plot.z)
        pages[pageId] = page.copy(
            inkStrokes = page.inkStrokes.map(::update),
            mathBlocks = page.mathBlocks.map(::updateMath),
            shapes = page.shapes.map(::updateShape),
            images = page.images.map(::updateImage),
            plots = page.plots.map(::updatePlot)
        )
        strokes[pageId] = strokes[pageId].orEmpty().map(::update).toMutableList()
        mathBlocks[pageId] = mathBlocks[pageId].orEmpty().map(::updateMath).toMutableList()
        shapes[pageId] = shapes[pageId].orEmpty().map(::updateShape).toMutableList()
        images[pageId] = images[pageId].orEmpty().map(::updateImage).toMutableList()
        plots[pageId] = plots[pageId].orEmpty().map(::updatePlot).toMutableList()
    }

    override suspend fun updateItemGroups(pageId: PageId, groups: Map<ItemId, String?>) {
        val pageGroups = groupIds.getOrPut(pageId) { mutableMapOf() }
        groups.forEach { (itemId, groupId) ->
            if (groupId == null) pageGroups.remove(itemId) else pageGroups[itemId] = groupId
        }
    }

    override suspend fun updateImageBlock(pageId: PageId, image: ImageBlock) {
        val list = images[pageId] ?: return
        val index = list.indexOfFirst { it.id == image.id }
        if (index >= 0) {
            list[index] = image
        }
    }

    override suspend fun deleteImageBlock(pageId: PageId, imageId: ItemId) {
        images[pageId]?.removeAll { it.id == imageId }
    }

    override suspend fun restoreImageBlock(pageId: PageId, image: ImageBlock) {
        val list = images.getOrPut(pageId) { mutableListOf() }
        list.removeAll { it.id == image.id }
        list += image
        list.sortBy { it.z }
    }

    override suspend fun deleteGeometryShapes(pageId: PageId, shapeIds: Set<ItemId>) {
        shapes[pageId]?.removeAll { it.id in shapeIds }
    }

    override suspend fun restoreGeometryShapes(pageId: PageId, shapes: List<GeometryShape>) {
        if (shapes.isEmpty()) return
        val list = this.shapes.getOrPut(pageId) { mutableListOf() }
        list.removeAll { existing -> shapes.any { it.id == existing.id } }
        list += shapes
        list.sortBy { it.z }
    }

    override suspend fun replacePageInkAndShapes(
        pageId: PageId,
        inkStrokes: List<InkStroke>,
        shapes: List<GeometryShape>
    ) {
        this.strokes[pageId] = inkStrokes.toMutableList()
        this.shapes[pageId] = shapes.toMutableList()
    }

    override suspend fun importNotebook(archive: NotebookArchive): NotebookWithFirstPage {
        val now = Instant.parse("2026-12-08T10:00:00Z")
        val notebook = archive.notebook.copy(
            id = NotebookId(id("notebook")),
            createdAt = now,
            updatedAt = now
        )
        notebooks += notebook
        val importedPages = archive.pages.sortedBy { it.position }.mapIndexed { index, source ->
            val page = source.copy(
                id = PageId(id("page")),
                notebookId = notebook.id,
                position = index
            )
            val importedVisible = source.inkStrokes.map { stroke ->
                stroke.copy(id = ItemId(id("stroke")))
            }
            val importedHidden = source.hiddenInkStrokes.map { stroke ->
                stroke.copy(id = ItemId(id("stroke")))
            }
            val sourceMap = source.inkStrokes.zip(importedVisible).associate { (old, new) -> old.id to new.id } +
                source.hiddenInkStrokes.zip(importedHidden).associate { (old, new) -> old.id to new.id }
            val sourceMathIds = source.mathBlocks.associate { it.id to ItemId(id("math")) }
            val importedMath = source.mathBlocks.map { block ->
                block.copy(
                    id = sourceMathIds.getValue(block.id),
                    sourceIds = block.sourceIds.mapNotNull { sourceMap[it] }.toSet(),
                    sourceMathId = block.sourceMathId?.let { sourceMathIds[it] }
                )
            }
            val mathMap = source.mathBlocks.zip(importedMath).associate { (old, new) -> old.id to new.id }
            pages[page.id] = page.copy(inkStrokes = emptyList(), hiddenInkStrokes = emptyList())
            strokes[page.id] = importedVisible.toMutableList()
            hiddenStrokes[page.id] = importedHidden.toMutableList()
            mathBlocks[page.id] = importedMath.toMutableList()
            shapes[page.id] = source.shapes.map { shape ->
                shape.copy(id = ItemId(id("shape")))
            }.toMutableList()
            images[page.id] = source.images.map { image ->
                image.copy(id = ItemId(id("image")))
            }.toMutableList()
            plots[page.id] = source.plots.map { plot ->
                plot.copy(
                    id = ItemId(id("plot")),
                    sourceMathId = plot.sourceMathId?.let { mathMap[it] }
                )
            }.toMutableList()
            groupIds[page.id] = mutableMapOf()
            lockedIds[page.id] = mutableSetOf()
            hiddenIds[page.id] = mutableSetOf()
            opacities[page.id] = mutableMapOf()
            page
        }
        return NotebookWithFirstPage(notebook, importedPages.first())
    }

    override suspend fun updatePageNotes(pageId: PageId, notes: String) {
        val page = pages[pageId] ?: return
        pages[pageId] = page.copy(notes = notes)
    }

    override suspend fun deleteNotebook(id: NotebookId) {
        if (failNextDelete) {
            failNextDelete = false
            error("delete failed")
        }
        notebooks.removeAll { it.id == id }
        pages.values
            .filter { it.notebookId == id }
            .forEach {
                pages.remove(it.id)
                strokes.remove(it.id)
                hiddenStrokes.remove(it.id)
                mathBlocks.remove(it.id)
                shapes.remove(it.id)
                images.remove(it.id)
                plots.remove(it.id)
                groupIds.remove(it.id)
                lockedIds.remove(it.id)
                hiddenIds.remove(it.id)
                opacities.remove(it.id)
            }
    }

    private fun pagesFor(notebookId: NotebookId): List<Page> = pages.values
        .filter { it.notebookId == notebookId }
        .sortedBy { it.position }
        .map { it.withItems() }

    private fun Page.withItems(): Page = copy(
        inkStrokes = strokes[id].orEmpty().toList(),
        hiddenInkStrokes = hiddenStrokes[id].orEmpty().toList(),
        mathBlocks = this@FakeNotebookRepository.mathBlocks[id].orEmpty().toList(),
        shapes = this@FakeNotebookRepository.shapes[id].orEmpty().toList(),
        images = this@FakeNotebookRepository.images[id].orEmpty().toList(),
        plots = this@FakeNotebookRepository.plots[id].orEmpty().toList(),
        groupIds = this@FakeNotebookRepository.groupIds[id].orEmpty().toMap(),
        lockedIds = this@FakeNotebookRepository.lockedIds[id].orEmpty().toSet(),
        hiddenIds = this@FakeNotebookRepository.hiddenIds[id].orEmpty().toSet(),
        opacities = this@FakeNotebookRepository.opacities[id].orEmpty().toMap()
    )

    private fun id(prefix: String): String = "$prefix-${++nextId}"
}
