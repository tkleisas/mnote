package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import dev.mnote.app.ui.editor.PageViewState

internal data class PageSurfaceOptions(
    val contentPadding: PaddingValues = PaddingValues(0.dp),
    val liveInkEnabled: Boolean = false,
    val laserActive: Boolean = false,
    val inkHistoryRevision: Int = 0,
    val pageView: PageViewState = PageViewState(),
    val onPageViewChange: ((PageViewState) -> Unit)? = null,
    val onPageAreaFractionChanged: ((Float) -> Unit)? = null
)

internal data class InkPageOptions(
    val liveInkEnabled: Boolean,
    val laserActive: Boolean,
    val historyRevision: Int,
    val cacheDryInk: Boolean
)
