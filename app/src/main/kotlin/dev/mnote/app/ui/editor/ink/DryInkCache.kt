package dev.mnote.app.ui.editor.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import dev.mnote.app.render.PageCanvasPainter
import dev.mnote.core.model.Page
import kotlin.math.ceil

/**
 * Caches the page background and persisted dry strokes at the current scale.
 * Newly persisted strokes are appended; erases, moves, and history changes
 * rebuild the cache.
 */
private const val NANOS_PER_MILLI = 1_000_000.0

internal class DryInkCache {
    private var bitmap: Bitmap? = null
    private var bitmapCanvas: Canvas? = null
    private var scale = 0f
    private var revision = Int.MIN_VALUE
    private var renderedCount = -1

    fun ensure(page: Page, pageScale: Float, historyRevision: Int) {
        val width = ceil(page.spec.widthPt * pageScale).toInt().coerceAtLeast(1)
        val height = ceil(page.spec.heightPt * pageScale).toInt().coerceAtLeast(1)
        val current = bitmap
        val rebuild = current == null ||
            current.width != width ||
            current.height != height ||
            this.scale != pageScale ||
            this.revision != historyRevision ||
            page.inkStrokes.size < renderedCount
        if (rebuild) {
            rebuild(page, pageScale, historyRevision, width, height)
        } else if (page.inkStrokes.size > renderedCount) {
            append(page, pageScale, renderedCount, page.inkStrokes.size)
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

    private fun rebuild(page: Page, pageScale: Float, historyRevision: Int, width: Int, height: Int) {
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
        PageCanvasPainter.draw(canvas, page, pageScale)
        val elapsedMs = (System.nanoTime() - started) / NANOS_PER_MILLI
        bitmap = target
        bitmapCanvas = canvas
        scale = pageScale
        revision = historyRevision
        renderedCount = page.inkStrokes.size
        Log.d(
            "MnoteInkCache",
            "rebuilt ${page.inkStrokes.size} strokes at ${pageScale}x in ${elapsedMs.toInt()} ms"
        )
    }

    private fun append(page: Page, pageScale: Float, fromIndex: Int, toIndex: Int) {
        val canvas = bitmapCanvas ?: return
        val renderer = CanvasStrokeRenderer.create()
        val matrix = android.graphics.Matrix().apply { setScale(pageScale, pageScale) }
        page.inkStrokes.subList(fromIndex, toIndex).forEach { inkStroke ->
            inkStroke.toInkStroke()?.let { stroke ->
                canvas.withMatrix(matrix) {
                    renderer.draw(this, stroke, matrix)
                }
            }
        }
        renderedCount = toIndex
    }
}
