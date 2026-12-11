package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import dev.mnote.app.ui.editor.PageViewState
import dev.mnote.app.ui.editor.formula.FormulaGhost
import dev.mnote.app.ui.editor.formula.FormulaGhostActions
import dev.mnote.app.ui.editor.geometry.GeometryActions
import dev.mnote.app.ui.editor.image.ImageBlockActions
import dev.mnote.app.ui.editor.math.MathBlockActions
import dev.mnote.app.ui.editor.plot.PlotBlockActions

internal data class PageSurfaceOptions(
    val contentPadding: PaddingValues = PaddingValues(0.dp),
    val liveInkEnabled: Boolean = false,
    val laserActive: Boolean = false,
    val inkHistoryRevision: Int = 0,
    val pageView: PageViewState = PageViewState(),
    val onPageViewChange: ((PageViewState) -> Unit)? = null,
    val mathActions: MathBlockActions = MathBlockActions(),
    val geometryActions: GeometryActions = GeometryActions(),
    val imageActions: ImageBlockActions = ImageBlockActions(),
    val plotActions: PlotBlockActions = PlotBlockActions(),
    val snapEnabled: Boolean = true,
    val fillShapes: Boolean = false,
    val showMeasurements: Boolean = true,
    val showGuides: Boolean = false,
    val onPageAreaFractionChanged: ((Float) -> Unit)? = null,
    val formulaGhost: FormulaGhost? = null,
    val formulaGhostActions: FormulaGhostActions = FormulaGhostActions(),
    val formulaAssistEnabled: Boolean = false
)

internal data class InkPageOptions(
    val liveInkEnabled: Boolean,
    val laserActive: Boolean,
    val historyRevision: Int,
    val cachePageContent: Boolean,
    val mathActions: MathBlockActions,
    val geometryActions: GeometryActions,
    val imageActions: ImageBlockActions,
    val plotActions: PlotBlockActions,
    val snapEnabled: Boolean,
    val fillShapes: Boolean,
    val showMeasurements: Boolean,
    val showGuides: Boolean,
    val formulaGhost: FormulaGhost? = null,
    val formulaGhostActions: FormulaGhostActions = FormulaGhostActions(),
    val formulaAssistEnabled: Boolean = false
)
