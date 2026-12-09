@file:Suppress("MagicNumber")

package dev.mnote.app.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import dev.mnote.app.geometry.GeometryRenderer
import dev.mnote.app.math.MathBlockRenderer
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageTemplate

/**
 * Draws a page in page-point coordinates. The same painter is used for PDF
 * export and for presentation snapshots; only the output scale differs.
 */
internal object PageCanvasPainter {
    private const val MM_TO_PT = 72f / 25.4f
    private const val GRID_SPACING_MM = 5f
    private const val LINE_SPACING_MM = 8f

    private val dotColor = Color.rgb(210, 204, 192)
    private val lineColor = Color.rgb(227, 221, 210)
    private val axisColor = Color.rgb(196, 189, 176)

    fun draw(canvas: Canvas, page: Page, scale: Float = 1f, showMeasurements: Boolean = true) {
        drawBackground(canvas, page, scale)
        val inkMatrix = Matrix().apply { setScale(scale, scale) }
        val inkRenderer = CanvasStrokeRenderer.create()
        // z is global across item kinds; preserve one interleaved order so the
        // page painter matches the stored document and the editor layers.
        val items = buildList<PageRenderItem> {
            page.images.forEach { add(PageRenderItem.Image(it.z, it)) }
            page.inkStrokes.forEach { add(PageRenderItem.Ink(it.z, it)) }
            page.shapes.forEach { add(PageRenderItem.Shape(it.z, it)) }
            page.mathBlocks.forEach { add(PageRenderItem.Math(it.z, it)) }
        }.sortedBy { it.z }

        items.forEach { item ->
            when (item) {
                is PageRenderItem.Image ->
                    ImageBlockRenderer.draw(canvas, listOf(item.block), scale)

                is PageRenderItem.Ink -> item.stroke.toInkStroke()?.let { stroke ->
                    canvas.withMatrix(inkMatrix) {
                        inkRenderer.draw(this, stroke, inkMatrix)
                    }
                }

                is PageRenderItem.Shape ->
                    GeometryRenderer.draw(canvas, item.shape, scale, showMeasurements)

                is PageRenderItem.Math ->
                    MathBlockRenderer.draw(canvas, item.block, scale)
            }
        }
    }

    private sealed interface PageRenderItem {
        val z: Int

        data class Image(override val z: Int, val block: ImageBlock) : PageRenderItem

        data class Ink(override val z: Int, val stroke: InkStroke) : PageRenderItem

        data class Shape(override val z: Int, val shape: GeometryShape) : PageRenderItem

        data class Math(override val z: Int, val block: MathBlock) : PageRenderItem
    }

    fun drawBackground(canvas: Canvas, page: Page, scale: Float = 1f) {
        canvas.drawColor(Color.WHITE)

        canvas.save()
        canvas.scale(scale, scale)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotColor }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }

        when (page.background) {
            PageTemplate.BLANK -> Unit

            PageTemplate.DOTTED -> drawDots(canvas, page, fill)

            PageTemplate.GRID -> drawGrid(canvas, page, line)

            PageTemplate.LINED -> drawLines(canvas, page, line)

            PageTemplate.AXES -> {
                drawGrid(canvas, page, line)
                drawAxes(canvas, page)
            }
        }
        canvas.restore()
    }

    private fun drawDots(canvas: Canvas, page: Page, paint: Paint) {
        val step = GRID_SPACING_MM * MM_TO_PT
        var x = step
        while (x < page.spec.widthPt) {
            var y = step
            while (y < page.spec.heightPt) {
                canvas.drawCircle(x, y, 0.7f, paint)
                y += step
            }
            x += step
        }
    }

    private fun drawGrid(canvas: Canvas, page: Page, paint: Paint) {
        val step = GRID_SPACING_MM * MM_TO_PT
        var x = step
        while (x < page.spec.widthPt) {
            canvas.drawLine(x, 0f, x, page.spec.heightPt, paint)
            x += step
        }
        var y = step
        while (y < page.spec.heightPt) {
            canvas.drawLine(0f, y, page.spec.widthPt, y, paint)
            y += step
        }
    }

    private fun drawLines(canvas: Canvas, page: Page, paint: Paint) {
        val step = LINE_SPACING_MM * MM_TO_PT
        var y = step
        while (y < page.spec.heightPt) {
            canvas.drawLine(0f, y, page.spec.widthPt, y, paint)
            y += step
        }
    }

    private fun drawAxes(canvas: Canvas, page: Page) {
        val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisColor
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawLine(
            page.spec.widthPt / 2f,
            0f,
            page.spec.widthPt / 2f,
            page.spec.heightPt,
            axis
        )
        canvas.drawLine(
            0f,
            page.spec.heightPt / 2f,
            page.spec.widthPt,
            page.spec.heightPt / 2f,
            axis
        )
    }
}
