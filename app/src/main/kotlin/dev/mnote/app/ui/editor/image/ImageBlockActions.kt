package dev.mnote.app.ui.editor.image

import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.ItemId

internal enum class ImageBlockInteraction { EDIT, MOVE }

internal data class ImageBlockActions(
    val onMove: (ItemId, Float, Float) -> Unit = { _, _, _ -> },
    val onResize: (ItemId, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    val onRotate: (ItemId, Float) -> Unit = { _, _ -> },
    val onDelete: (ImageBlock) -> Unit = {}
)
