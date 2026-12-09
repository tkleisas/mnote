package dev.mnote.app.ui.editor.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.mnote.app.ui.editor.InkToolConfig
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageViewport

@Composable
internal fun PageInkSurface(
    page: Page,
    toolConfig: InkToolConfig,
    callbacks: InkCallbacks,
    options: PageSurfaceOptions,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.padding(options.contentPadding),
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
        val pageWidth = with(density) {
            (page.spec.widthPt * viewport.scale).toDp()
        }
        val pageHeight = with(density) {
            (page.spec.heightPt * viewport.scale).toDp()
        }
        val areaDenominator =
            (constraints.maxWidth.toFloat() * constraints.maxHeight).coerceAtLeast(1f)
        val pageAreaFraction = (
            page.spec.widthPt * viewport.scale *
                page.spec.heightPt * viewport.scale
            ) / areaDenominator
        SideEffect {
            options.onPageAreaFractionChanged?.invoke(pageAreaFraction)
        }

        Box(
            modifier = Modifier
                .size(width = pageWidth, height = pageHeight)
                .shadow(elevation = 6.dp, shape = RoundedCornerShape(2.dp))
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White)
        ) {
            InkPage(
                page = page,
                pageScale = viewport.scale,
                toolConfig = toolConfig,
                callbacks = callbacks,
                options = InkPageOptions(
                    liveInkEnabled = options.liveInkEnabled,
                    laserActive = options.laserActive,
                    historyRevision = options.inkHistoryRevision
                )
            )
        }
    }
}
