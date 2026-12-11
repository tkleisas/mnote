package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageViewport
import kotlin.math.roundToInt

@Suppress("LongMethod")
@Composable
internal fun PageInkSurface(
    page: Page,
    toolConfig: InkToolConfig,
    callbacks: InkCallbacks,
    options: PageSurfaceOptions,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .padding(options.contentPadding)
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val viewport = remember(constraints.maxWidth, constraints.maxHeight, page.spec) {
            PageViewport.fit(
                spec = page.spec,
                containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f),
                containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            )
        }
        val scale = viewport.scale * options.pageView.zoom
        val pageWidth = with(density) {
            (page.spec.widthPt * scale).toDp()
        }
        val pageHeight = with(density) {
            (page.spec.heightPt * scale).toDp()
        }
        val maxPanX = (
            (page.spec.widthPt * scale - constraints.maxWidth) / 2f / scale
            ).coerceAtLeast(0f)
        val maxPanY = (
            (page.spec.heightPt * scale - constraints.maxHeight) / 2f / scale
            ).coerceAtLeast(0f)
        val panX = options.pageView.panX.coerceIn(-maxPanX, maxPanX)
        val panY = options.pageView.panY.coerceIn(-maxPanY, maxPanY)
        val areaDenominator =
            (constraints.maxWidth.toFloat() * constraints.maxHeight).coerceAtLeast(1f)
        val pageAreaFraction = (
            page.spec.widthPt * scale *
                page.spec.heightPt * scale
            ) / areaDenominator
        SideEffect {
            options.onPageAreaFractionChanged?.invoke(pageAreaFraction)
        }

        Box(
            modifier = Modifier
                .requiredSize(width = pageWidth, height = pageHeight)
                .offset {
                    IntOffset(
                        x = (panX * scale).roundToInt(),
                        y = (panY * scale).roundToInt()
                    )
                }
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(2.dp))
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White)
        ) {
            InkPage(
                page = page,
                pageScale = scale,
                toolConfig = toolConfig,
                callbacks = callbacks,
                options = InkPageOptions(
                    liveInkEnabled = options.liveInkEnabled,
                    laserActive = options.laserActive,
                    historyRevision = options.inkHistoryRevision,
                    cachePageContent = options.pageView.zoom == dev.mnote.app.ui.editor.PageViewState.MIN_ZOOM,
                    mathActions = options.mathActions,
                    geometryActions = options.geometryActions,
                    imageActions = options.imageActions,
                    plotActions = options.plotActions,
                    snapEnabled = options.snapEnabled,
                    fillShapes = options.fillShapes,
                    showMeasurements = options.showMeasurements,
                    showGuides = options.showGuides,
                    formulaGhost = options.formulaGhost,
                    formulaGhostActions = options.formulaGhostActions,
                    formulaAssistEnabled = options.formulaAssistEnabled
                ),
                onPan = { dx, dy ->
                    val current = options.pageView
                    options.onPageViewChange?.invoke(
                        current.copy(
                            panX = (panX + dx).coerceIn(-maxPanX, maxPanX),
                            panY = (panY + dy).coerceIn(-maxPanY, maxPanY)
                        )
                    )
                }
            )
        }
    }
}
