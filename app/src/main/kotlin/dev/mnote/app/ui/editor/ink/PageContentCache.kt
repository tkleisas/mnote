@file:Suppress("LongParameterList")

package dev.mnote.app.ui.editor.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.render.PageContentRenderer
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.Page
import kotlin.math.ceil

private const val NANOS_PER_MILLI = 1_000_000.0

/**
 * Caches the page background and all persisted content (images, ink, geometry,
 * and math) in one z-sorted bitmap at the current scale. New strokes are
 * appended on top, which is correct because new items receive the next global z.
 * Geometry/math edits rebuild the cache; transient drag previews stay in their
 * interactive layers above the cached page.
 */
internal class PageContentCache {
    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var scale = 0f
    private var revision = Int.MIN_VALUE
    private var contentSignature = Int.MIN_VALUE
    private var showMeasurements = true
    private var renderedCount = -1

    fun ensure(
        page: Page,
        pageScale: Float,
        historyRevision: Int,
        signature: Int,
        showMeasurements: Boolean,
        excludedShapeIds: Set<ItemId>,
        excludedMathIds: Set<ItemId>,
        excludedImageIds: Set<ItemId>,
        excludedPlotIds: Set<ItemId>,
        decodedStrokes: Map<ItemId, Stroke>,
        strokes: List<Stroke>,
        persistedCount: Int
    ) {
        val width = ceil(page.spec.widthPt * pageScale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * pageScale).toInt().coerceAtLeast(1)
        val current = bitmap
        val rebuild = current == null ||
            current.width != width ||
            current.height != height ||
            this.scale != pageScale ||
            this.revision != historyRevision ||
            this.contentSignature != signature ||
            this.showMeasurements != showMeasurements ||
            persistedCount < renderedCount
        if (rebuild) {
            rebuild(
                page = page,
                pageScale = pageScale,
                historyRevision = historyRevision,
                signature = signature,
                showMeasurements = showMeasurements,
                excludedShapeIds = excludedShapeIds,
                excludedMathIds = excludedMathIds,
                excludedImageIds = excludedImageIds,
                excludedPlotIds = excludedPlotIds,
                decodedStrokes = decodedStrokes
            )
            renderedCount = persistedCount
        } else if (persistedCount > renderedCount) {
            append(pageScale, strokes, renderedCount, persistedCount)
            renderedCount = persistedCount
        }
    }

    fun draw(canvas: Canvas) {
        bitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
    }

    fun dispose() {
        bitmap?.recycle()
        bitmap = null
        bitmapCanvas = null
        renderedCount = -1
    }

    private fun rebuild(
        page: Page,
        pageScale: Float,
        historyRevision: Int,
        signature: Int,
        showMeasurements: Boolean,
        excludedShapeIds: Set<ItemId>,
        excludedMathIds: Set<ItemId>,
        excludedImageIds: Set<ItemId>,
        excludedPlotIds: Set<ItemId>,
        decodedStrokes: Map<ItemId, Stroke>
    ) {
        val width = ceil(page.spec.widthPt * pageScale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * pageScale).toInt().coerceAtLeast(1)
        val current = bitmap
        val target = if (current == null || current.width != width || current.height != height) {
            current?.recycle()
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } else {
            current
        }
        val canvas = bitmapCanvas?.takeIf { it.width == width && it.height == height }
            ?: Canvas(target)
        val started = System.nanoTime()
        PageContentRenderer.draw(
            canvas = canvas,
            page = page,
            scale = pageScale,
            showMeasurements = showMeasurements,
            excludedShapeIds = excludedShapeIds,
            excludedMathIds = excludedMathIds,
            excludedImageIds = excludedImageIds,
            excludedPlotIds = excludedPlotIds,
            strokeFor = { decodedStrokes[it.id] }
        )
        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        bitmap = target
        bitmapCanvas = canvas
        scale = pageScale
        revision = historyRevision
        contentSignature = signature
        this.showMeasurements = showMeasurements
        Log.d(
            "MnotePageCache",
            "rebuilt ${page.inkStrokes.size} strokes at ${pageScale}x in ${elapsedMs.toInt()} ms"
        )
    }

    private fun append(pageScale: Float, strokes: List<Stroke>, fromIndex: Int, toIndex: Int) {
        val canvas = bitmapCanvas ?: return
        val renderer = CanvasStrokeRenderer.create()
        val matrix = android.graphics.Matrix().apply { setScale(pageScale, pageScale) }
        for (index in fromIndex until minOf(toIndex, strokes.size)) {
            canvas.withMatrix(matrix) {
                renderer.draw(this, strokes[index], matrix)
            }
        }
    }
}
