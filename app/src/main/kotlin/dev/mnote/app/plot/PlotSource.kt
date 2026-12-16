package dev.mnote.app.plot

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PlotBlock

@Suppress("ReturnCount")
internal fun PlotBlock.isStale(page: Page): Boolean {
    val sourceId = sourceMathId ?: return false
    val source = page.mathBlocks.firstOrNull { it.id == sourceId } ?: return true
    return source.latex != sourceRevision
}

internal fun PlotBlock.accessibilityLabel(): String {
    val label = style.title?.takeIf { it.isNotBlank() }
        ?: spec.expressionLatex.takeIf { it.isNotBlank() }
        ?: "Plot"
    return label
}

internal fun Page.stalePlotIds(): Set<ItemId> = plots.filter { it.isStale(this) }.map { it.id }.toSet()
