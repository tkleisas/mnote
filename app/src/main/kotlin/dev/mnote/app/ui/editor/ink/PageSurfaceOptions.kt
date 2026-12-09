package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp

internal data class PageSurfaceOptions(
    val contentPadding: PaddingValues = PaddingValues(0.dp),
    val liveInkEnabled: Boolean = false,
    val laserActive: Boolean = false,
    val inkHistoryRevision: Int = 0,
    val onPageAreaFractionChanged: ((Float) -> Unit)? = null
)

internal data class InkPageOptions(val liveInkEnabled: Boolean, val laserActive: Boolean, val historyRevision: Int)
