package dev.mnote.app.ui.editor

import android.net.Uri
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

internal fun EditorViewModel.exportPng(destination: Uri) {
    val page = state.value.page ?: return
    val exporter = pngExporter ?: return
    viewModelScope.launch {
        updateState { it.copy(pngExportStatus = ExportStatus.EXPORTING) }
        runCatching { exporter.export(page, destination) }
            .onSuccess {
                updateState { it.copy(pngExportStatus = ExportStatus.SUCCESS) }
            }
            .onFailure {
                updateState { it.copy(pngExportStatus = ExportStatus.FAILED) }
            }
    }
}

internal fun EditorViewModel.consumePngExportStatus() {
    updateState { it.copy(pngExportStatus = ExportStatus.IDLE) }
}
