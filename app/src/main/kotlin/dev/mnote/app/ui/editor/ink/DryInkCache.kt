package dev.mnote.app.ui.editor.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import dev.mnote.app.render.ImageBlockRenderer
import dev.mnote.app.render.PageCanvasPainter
import dev.mnote.core.model.Page
import kotlin.math.ceil

private const val NANOS_PER_MILLI = 1_000_000.0

/**
 * Caches the page background and persisted dry strokes at the current scale.
 * Newly persisted strokes are appended; erases, moves, and history changes
 * rebuild the cache. The caller supplies strokes that are already decoded, so
 * opening a large page does not decode its inputs twice.
 */
internal class DryInkCache {
    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var scale = 0f
    private var revision = Int.MIN_VALUE
    private var renderedCount = -1

    fun ensure(page: Page, pageScale: Float, historyRevision: Int, strokes: List<Stroke>, persistedCount: Int) {
        val width = ceil(page.spec.widthPt * pageScale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * pageScale).toInt().coerceAtLeast(1)
        val current = bitmap
        val rebuild = current == null ||
            current.width != width ||
            current.height != height ||
            this.scale != pageScale ||
            this.revision != historyRevision ||
            persistedCount < renderedCount
        if (rebuild) {
            rebuild(page, pageScale, historyRevision, strokes, persistedCount)
        } else if (persistedCount > renderedCount) {
            append(pageScale, strokes, renderedCount, persistedCount)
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
        strokes: List<Stroke>,
        persistedCount: Int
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
        PageCanvasPainter.drawBackground(canvas, page, pageScale)
        ImageBlockRenderer.draw(canvas, page.images, pageScale)
        drawStrokes(canvas, pageScale, strokes, 0, persistedCount)
        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        bitmap = target
        bitmapCanvas = canvas
        scale = pageScale
        revision = historyRevision
        renderedCount = persistedCount
        Log.d(
            "MnoteInkCache",
            "rebuilt $persistedCount strokes at ${pageScale}x in ${elapsedMs.toInt()} ms"
        )
    }

    private fun append(pageScale: Float, strokes: List<Stroke>, fromIndex: Int, toIndex: Int) {
        val canvas = bitmapCanvas ?: return
        drawStrokes(canvas, pageScale, strokes, fromIndex, toIndex)
        renderedCount = toIndex
    }

    private fun drawStrokes(canvas: Canvas, pageScale: Float, strokes: List<Stroke>, fromIndex: Int, toIndex: Int) {
        val renderer = CanvasStrokeRenderer.create()
        val matrix = android.graphics.Matrix().apply { setScale(pageScale, pageScale) }
        for (index in fromIndex until minOf(toIndex, strokes.size)) {
            canvas.withMatrix(matrix) {
                renderer.draw(this, strokes[index], matrix)
            }
        }
    }
}
