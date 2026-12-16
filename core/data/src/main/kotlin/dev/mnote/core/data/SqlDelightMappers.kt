package dev.mnote.core.data

import dev.mnote.core.data.db.Notebook as NotebookRow
import dev.mnote.core.data.db.Page as PageRow
import dev.mnote.core.data.db.PageItem as PageItemRow
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Notebook
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookSummary
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCamera3D
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotDash
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.PlotSurfaceStyle
import java.time.Instant

internal fun NotebookRow.toDomain(): Notebook = Notebook(
    id = NotebookId(id),
    title = title,
    pageSpec = PageSpec(defaultPageWidth.toFloat(), defaultPageHeight.toFloat()),
    defaultTemplate = PageTemplate.valueOf(defaultTemplate),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

internal fun NotebookRow.toSummary(): NotebookSummary = NotebookSummary(
    id = NotebookId(id),
    title = title,
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

internal fun PageRow.toDomain(items: List<PageItemRow>, imageAssets: ImageAssetStore): Page {
    items.forEach { item ->
        check(
            item.kind == INK_ITEM_KIND ||
                item.kind == MATH_ITEM_KIND ||
                item.kind == GEOMETRY_ITEM_KIND ||
                item.kind == IMAGE_ITEM_KIND ||
                item.kind == PLOT_ITEM_KIND
        ) { "Unsupported page item kind: ${item.kind}" }
    }
    val inkRows = items.filter { it.kind == INK_ITEM_KIND }
    val strokes = inkRows.filter { it.visible != 0L }.map { it.toInkStroke() }
    val hiddenStrokes = inkRows.filter { it.visible == 0L }.map { it.toInkStroke() }
    val math = items.filter { it.kind == MATH_ITEM_KIND }.map { it.toMathBlock() }
    val shapes = items.filter { it.kind == GEOMETRY_ITEM_KIND }.map { it.toGeometryShape() }
    val images = items.filter { it.kind == IMAGE_ITEM_KIND }.map { it.toImageBlock(imageAssets) }
    val plots = items.filter { it.kind == PLOT_ITEM_KIND }.map { it.toPlotBlock() }
    val groupIds = items.mapNotNull { item ->
        item.groupId?.let { ItemId(item.id) to it }
    }.toMap()
    val lockedIds = items.filter { it.locked != 0L }.map { ItemId(it.id) }.toSet()
    val hiddenIds = items.filter { it.userHidden != 0L }.map { ItemId(it.id) }.toSet()
    val opacities = items.filter { it.opacity < 1.0 }
        .associate { ItemId(it.id) to it.opacity.toFloat() }
    return Page(
        id = PageId(id),
        notebookId = NotebookId(notebookId),
        position = position.toInt(),
        spec = PageSpec(width.toFloat(), height.toFloat()),
        background = PageTemplate.valueOf(background),
        notes = notes,
        inkStrokes = strokes,
        mathBlocks = math,
        shapes = shapes,
        images = images,
        plots = plots,
        hiddenInkStrokes = hiddenStrokes,
        groupIds = groupIds,
        lockedIds = lockedIds,
        hiddenIds = hiddenIds,
        opacities = opacities
    )
}

internal fun PageItemRow.toInkStroke(): InkStroke {
    val decoded = InkPayloadCodec.decode(payload)
    return InkStroke(
        id = ItemId(id),
        z = z.toInt(),
        input = decoded.input,
        brush = decoded.brush,
        createdAt = Instant.ofEpochMilli(createdAt)
    )
}

internal fun PageItemRow.toMathBlock(): MathBlock {
    val decoded = MathPayloadCodec.decode(payload).block
    return MathBlock(
        id = ItemId(id),
        z = z.toInt(),
        x = decoded.x,
        y = decoded.y,
        width = decoded.width,
        height = decoded.height,
        latex = decoded.latex,
        svg = decoded.svg,
        svgWidth = decoded.svgWidth,
        svgHeight = decoded.svgHeight,
        createdAt = Instant.ofEpochMilli(createdAt),
        sourceIds = sourceIds.orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
            .map(::ItemId)
            .toSet(),
        rotationDegrees = decoded.rotationDegrees,
        sourceMathId = decoded.sourceMathId,
        sourceRevision = decoded.sourceRevision,
        kernelOperation = decoded.kernelOperation
    )
}

internal fun PageItemRow.toGeometryShape(): GeometryShape {
    val decoded = GeometryPayloadCodec.decode(payload).shape
    return GeometryShape(
        id = ItemId(id),
        z = z.toInt(),
        kind = decoded.kind,
        points = decoded.points,
        style = decoded.style,
        text = decoded.text,
        createdAt = Instant.ofEpochMilli(createdAt),
        rotationDegrees = decoded.rotationDegrees
    )
}

internal fun PageItemRow.toPlotBlock(): PlotBlock {
    val decoded = PlotPayloadCodec.decode(payload)
    return PlotBlock(
        id = ItemId(id),
        z = z.toInt(),
        x = decoded.x,
        y = decoded.y,
        width = decoded.width,
        height = decoded.height,
        spec = decoded.spec,
        style = decoded.style,
        createdAt = Instant.ofEpochMilli(createdAt),
        rotationDegrees = decoded.rotationDegrees,
        sourceMathId = decoded.sourceMathId,
        sourceRevision = decoded.sourceRevision
    )
}

internal fun PageItemRow.toImageBlock(imageAssets: ImageAssetStore): ImageBlock {
    val decoded = ImagePayloadCodec.decode(payload)
    val png = decoded.png ?: decoded.asset?.let(imageAssets::read)
        ?: error("Image asset ${decoded.asset} is missing")
    return ImageBlock(
        id = ItemId(id),
        z = z.toInt(),
        x = decoded.x,
        y = decoded.y,
        width = decoded.width,
        height = decoded.height,
        png = png,
        createdAt = Instant.ofEpochMilli(createdAt),
        rotationDegrees = decoded.rotationDegrees
    )
}
