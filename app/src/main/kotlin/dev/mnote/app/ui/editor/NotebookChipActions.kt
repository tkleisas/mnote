package dev.mnote.app.ui.editor

internal data class NotebookChipActions(
    val onBack: () -> Unit,
    val onPages: () -> Unit,
    val onNotes: () -> Unit,
    val onPresent: () -> Unit,
    val onExport: () -> Unit,
    val onExportPng: () -> Unit = {},
    val onFocus: () -> Unit,
    val onMath: () -> Unit = {},
    val onPlot: () -> Unit = {}
)
