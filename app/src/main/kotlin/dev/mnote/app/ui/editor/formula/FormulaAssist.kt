@file:Suppress("MagicNumber", "ReturnCount")

package dev.mnote.app.ui.editor.formula

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.core.graphics.withMatrix
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import dev.mnote.app.ui.editor.ink.pagePoints
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class FormulaBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun expanded(margin: Float): FormulaBounds = FormulaBounds(
        left = left - margin,
        top = top - margin,
        right = right + margin,
        bottom = bottom + margin
    )

    fun union(other: FormulaBounds): FormulaBounds = FormulaBounds(
        left = min(left, other.left),
        top = min(top, other.top),
        right = max(right, other.right),
        bottom = max(bottom, other.bottom)
    )

    fun intersects(other: FormulaBounds, margin: Float = 0f): Boolean = left <= other.right + margin &&
        right >= other.left - margin &&
        top <= other.bottom + margin &&
        bottom >= other.top - margin

    fun clampedTo(page: Page): FormulaBounds = FormulaBounds(
        left = left.coerceIn(0f, page.spec.widthPt),
        top = top.coerceIn(0f, page.spec.heightPt),
        right = right.coerceIn(0f, page.spec.widthPt),
        bottom = bottom.coerceIn(0f, page.spec.heightPt)
    )
}

data class FormulaCandidate(val id: Long, val pageId: PageId, val strokeIds: Set<ItemId>, val bounds: FormulaBounds)

data class FormulaGhost(
    val candidateId: Long,
    val pageId: PageId,
    val strokeIds: Set<ItemId>,
    val bounds: FormulaBounds,
    val latex: String,
    val svg: String,
    val svgWidth: Float,
    val svgHeight: Float,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val sampleId: String? = null
)

enum class FormulaAssistStatus {
    IDLE,
    COLLECTING,
    RECOGNIZING,
    GHOST
}

enum class FormulaAssistNotice {
    MODEL_MISSING,
    RECOGNITION_FAILED,
    NO_TEXT
}

internal data class FormulaGhostActions(
    val onApprove: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onResize: (Float) -> Unit = {},
    val onEdit: () -> Unit = {}
)

data class FormulaAssistUiState(
    val enabled: Boolean = false,
    val status: FormulaAssistStatus = FormulaAssistStatus.IDLE,
    val ghost: FormulaGhost? = null,
    val notice: FormulaAssistNotice? = null,
    val editingGhost: Boolean = false
)

private const val MIN_GHOST_SCALE = 0.05f

internal object FormulaCandidateRasterizer {
    private const val MAX_DIMENSION_PX = 1024
    private const val MIN_SCALE = 1f
    private const val MAX_SCALE = 4f
    private const val PADDING_PT = 6f

    fun render(page: Page, candidate: FormulaCandidate): Bitmap? {
        val strokes = page.inkStrokes.filter { it.id in candidate.strokeIds }
        if (strokes.isEmpty()) return null
        val bounds = candidate.bounds.expanded(PADDING_PT).clampedTo(page)
        return renderStrokes(strokes, bounds)
    }

    fun renderSourceStrokes(strokes: List<InkStroke>): Bitmap? {
        if (strokes.isEmpty()) return null
        val bounds = boundsFor(strokes) ?: return null
        return renderStrokes(strokes, bounds.expanded(PADDING_PT))
    }

    fun boundsFor(strokes: List<InkStroke>, page: Page): FormulaBounds? = boundsFor(strokes)?.clampedTo(page)

    private fun boundsFor(strokes: List<InkStroke>): FormulaBounds? {
        val points = strokes.flatMap { stroke ->
            stroke.toInkStroke()?.pagePoints().orEmpty()
        }
        if (points.isEmpty()) return null
        val padding = strokes.maxOf { it.brush.sizePt } / 2f + PADDING_PT
        return FormulaBounds(
            left = points.minOf { it.x },
            top = points.minOf { it.y },
            right = points.maxOf { it.x },
            bottom = points.maxOf { it.y }
        ).expanded(padding)
    }

    @Suppress("ReturnCount")
    private fun renderStrokes(strokes: List<InkStroke>, bounds: FormulaBounds): Bitmap? {
        if (bounds.width <= 0f || bounds.height <= 0f) return null
        val scale = (MAX_DIMENSION_PX / max(bounds.width, bounds.height))
            .coerceIn(MIN_SCALE, MAX_SCALE)
        val width = ceil(bounds.width * scale).toInt().coerceAtLeast(1)
        val height = ceil(bounds.height * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val matrix = Matrix().apply {
            setTranslate(-bounds.left, -bounds.top)
            postScale(scale, scale)
        }
        val renderer = CanvasStrokeRenderer.create()
        var drawn = 0
        strokes.forEach { stroke ->
            val ink = stroke.toInkStroke() ?: return@forEach
            canvas.withMatrix(matrix) {
                renderer.draw(this, ink, matrix)
            }
            drawn++
        }
        if (drawn == 0) {
            bitmap.recycle()
            return null
        }
        return bitmap
    }
}

internal fun formulaSourceStrokes(page: Page, block: MathBlock): List<InkStroke> {
    val sourceIds = block.sourceIds
    if (sourceIds.isEmpty()) return emptyList()
    return (page.hiddenInkStrokes + page.inkStrokes)
        .filter { it.id in sourceIds }
        .distinctBy { it.id }
        .sortedBy { it.z }
}

internal fun fitGhost(
    candidate: FormulaCandidate,
    latex: String,
    svg: String,
    svgWidth: Float,
    svgHeight: Float,
    sampleId: String? = null
): FormulaGhost {
    val scale = min(
        candidate.bounds.width / svgWidth,
        candidate.bounds.height / svgHeight
    ).coerceAtLeast(MIN_GHOST_SCALE)
    val width = svgWidth * scale
    val height = svgHeight * scale
    return FormulaGhost(
        candidateId = candidate.id,
        pageId = candidate.pageId,
        strokeIds = candidate.strokeIds,
        bounds = candidate.bounds,
        latex = latex,
        svg = svg,
        svgWidth = svgWidth,
        svgHeight = svgHeight,
        x = candidate.bounds.centerX - width / 2f,
        y = candidate.bounds.centerY - height / 2f,
        width = width,
        height = height,
        sampleId = sampleId
    )
}
