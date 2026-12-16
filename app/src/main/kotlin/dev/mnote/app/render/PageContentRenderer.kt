@file:Suppress("CyclomaticComplexMethod", "LongParameterList", "MagicNumber")

package dev.mnote.app.render

import android.graphics.Canvas
import android.graphics.Matrix
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.geometry.GeometryRenderer
import dev.mnote.app.math.MathBlockRenderer
import dev.mnote.app.plot.PlotRenderer
import dev.mnote.app.plot.isStale
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Page
import kotlin.math.roundToInt

/**
 * Draws page content in one interleaved global-z sequence.
 *
 * The export/presentation painter resolves ink directly. The interactive editor
 * supplies already-decoded strokes and can apply a temporary lasso transform
 * without changing the z-order.
 */
internal object PageContentRenderer {
    fun draw(
        canvas: Canvas,
        page: Page,
        scale: Float,
        showMeasurements: Boolean,
        excludedShapeIds: Set<ItemId> = emptySet(),
        excludedMathIds: Set<ItemId> = emptySet(),
        excludedImageIds: Set<ItemId> = emptySet(),
        excludedPlotIds: Set<ItemId> = emptySet(),
        strokeFor: (InkStroke) -> Stroke? = { it.toInkStroke() },
        matrixForStroke: (InkStroke, Matrix) -> Matrix = { _, base -> base }
    ) {
        PageCanvasPainter.drawBackground(canvas, page, scale)
        val baseMatrix = Matrix().apply { setScale(scale, scale) }
        val inkRenderer = CanvasStrokeRenderer.create()
        pageRenderItems(page).forEach { item ->
            val itemId = item.objectId()
            if (itemId in page.hiddenIds) return@forEach
            val opacity = page.opacities[itemId] ?: 1f
            val alpha = (opacity * 255f).roundToInt().coerceIn(0, 255)
            val layered = alpha < 255
            if (layered) {
                canvas.saveLayerAlpha(
                    0f,
                    0f,
                    canvas.width.toFloat(),
                    canvas.height.toFloat(),
                    alpha
                )
            }
            when (item) {
                is PageRenderItem.Image -> if (item.block.id !in excludedImageIds) {
                    ImageBlockRenderer.draw(canvas, listOf(item.block), scale)
                }

                is PageRenderItem.Ink -> strokeFor(item.stroke)?.let { stroke ->
                    val matrix = matrixForStroke(item.stroke, baseMatrix)
                    canvas.withMatrix(matrix) {
                        inkRenderer.draw(this, stroke, matrix)
                    }
                }

                is PageRenderItem.Shape -> if (item.shape.id !in excludedShapeIds) {
                    GeometryRenderer.draw(canvas, item.shape, scale, showMeasurements)
                }

                is PageRenderItem.Math -> if (item.block.id !in excludedMathIds) {
                    MathBlockRenderer.draw(canvas, item.block, scale)
                }

                is PageRenderItem.Plot -> if (item.block.id !in excludedPlotIds) {
                    PlotRenderer.draw(
                        canvas,
                        item.block,
                        scale,
                        stale = item.block.isStale(page)
                    )
                }
            }
            if (layered) canvas.restore()
        }
    }

    private fun PageRenderItem.objectId(): ItemId = when (this) {
        is PageRenderItem.Image -> block.id
        is PageRenderItem.Ink -> stroke.id
        is PageRenderItem.Shape -> shape.id
        is PageRenderItem.Math -> block.id
        is PageRenderItem.Plot -> block.id
    }
}
