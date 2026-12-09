package dev.mnote.app.ui.editor

internal data class NotebookChipActions(
    val onBack: () -> Unit,
    val onPages: () -> Unit,
    val onPresent: () -> Unit,
    val onExport: () -> Unit,
    val onFocus: () -> Unit
)
