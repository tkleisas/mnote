package dev.mnote.app.ui.editor

import dev.mnote.core.model.PageId

internal data class PageManagerActions(
    val onSelect: (PageId) -> Unit,
    val onMove: (PageId, Int) -> Unit,
    val onAdd: () -> Unit,
    val onDuplicate: (PageId) -> Unit,
    val onDelete: (PageId) -> Unit,
    val onDismiss: () -> Unit
)
