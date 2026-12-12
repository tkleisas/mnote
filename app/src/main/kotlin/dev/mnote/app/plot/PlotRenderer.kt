@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "LoopWithTooManyJumpStatements",
    "MagicNumber",
    "NestedBlockDepth",
    "TooManyFunctions"
)

package dev.mnote.app.plot

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotDash
import dev.mnote.core.model.PlotSpec
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object PlotRenderer {
    private const val PADDING_LEFT = 28f
    private const val PADDING_TOP = 18f
    private const val PADDING_RIGHT = 14f
    private const val PADDING_BOTTOM = 22f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    fun draw(canvas: Canvas, block: PlotBlock, scale: Float, stale: Boolean = false) {
        canvas.save()
        canvas.translate(
            (block.x + block.width / 2f) * scale,
            (block.y + block.height / 2f) * scale
        )
        canvas.rotate(block.rotationDegrees)
        canvas.translate(-block.width * scale / 2f, -block.height * scale / 2f)
        canvas.scale(scale, scale)
        block.style.backgroundColorArgb?.let { color ->
            fill.color = color
            canvas.drawRect(0f, 0f, block.width, block.height, fill)
        }
        when (val spec = block.spec) {
            is PlotSpec.Curve2D -> drawCurve2D(canvas, block, spec)
            is PlotSpec.Surface3D -> drawSurface3D(canvas, block, spec)
        }
        if (stale) {
            drawStaleBadge(canvas, block)
        }
        canvas.restore()
    }

    private fun drawCurve2D(canvas: Canvas, block: PlotBlock, spec: PlotSpec.Curve2D) {
        val left = PADDING_LEFT
        val top = PADDING_TOP
        val right = max(left + 1f, block.width - PADDING_RIGHT)
        val bottom = max(top + 1f, block.height - PADDING_BOTTOM)
        val yMin = spec.yMin ?: spec.series.flatMap { series ->
            series.points.map { it.y }
        }.minOrNull() ?: -1.0
        val yMax = spec.yMax ?: spec.series.flatMap { series ->
            series.points.map { it.y }
        }.maxOrNull() ?: 1.0
        val safeYMin = min(yMin, yMax)
        val safeYMax = max(yMin, yMax).takeIf { it > safeYMin } ?: (safeYMin + 1.0)

        fun xToCanvas(x: Double): Float = left + (
            (x - spec.xMin) / (spec.xMax - spec.xMin) * (right - left)
            ).toFloat()

        fun yToCanvas(y: Double): Float = bottom - (
            (y - safeYMin) / (safeYMax - safeYMin) * (bottom - top)
            ).toFloat()

        drawFrame(canvas, block, left, top, right, bottom)
        if (block.style.showGrid) {
            drawGrid(canvas, block.style.gridColorArgb, left, top, right, bottom)
        }
        spec.series.forEach { series ->
            val seriesStyle = series.style
            stroke.color = seriesStyle.colorArgb
            stroke.alpha = (seriesStyle.opacity * 255f).toInt().coerceIn(0, 255)
            stroke.strokeWidth = seriesStyle.widthPt
            stroke.pathEffect = dashEffect(seriesStyle.dash, seriesStyle.widthPt)
            val path = Path()
            var started = false
            series.points.forEach { point ->
                if (!point.x.isFinite() || !point.y.isFinite()) {
                    started = false
                    return@forEach
                }
                val x = xToCanvas(point.x)
                val y = yToCanvas(point.y)
                if (started) path.lineTo(x, y) else path.moveTo(x, y)
                started = true
            }
            canvas.drawPath(path, stroke)
            if (seriesStyle.showMarkers) {
                series.points.forEach { point ->
                    if (point.x.isFinite() && point.y.isFinite()) {
                        canvas.drawCircle(
                            xToCanvas(point.x),
                            yToCanvas(point.y),
                            2f,
                            fill.apply {
                                color = seriesStyle.colorArgb
                                alpha = (seriesStyle.opacity * 255f).toInt().coerceIn(0, 255)
                            }
                        )
                    }
                }
            }
        }
        if (block.style.showAxes) {
            drawAxisLabels(canvas, block, spec, left, top, right, bottom, safeYMin, safeYMax)
        }
    }

    private fun drawStaleBadge(canvas: Canvas, block: PlotBlock) {
        stroke.pathEffect = DashPathEffect(floatArrayOf(6f, 5f), 0f)
        stroke.strokeWidth = 1.5f
        stroke.alpha = 255
        stroke.color = STALE_COLOR
        canvas.drawRect(1f, 1f, block.width - 1f, block.height - 1f, stroke)
        stroke.pathEffect = null
        val radius = 7f
        val centerX = block.width - radius - 3f
        val centerY = radius + 3f
        fill.color = STALE_COLOR
        fill.alpha = 255
        canvas.drawCircle(centerX, centerY, radius, fill)
        text.color = android.graphics.Color.WHITE
        text.textSize = 9f
        text.textAlign = Paint.Align.CENTER
        canvas.drawText("!", centerX, centerY + 3f, text)
    }

    private fun drawFrame(canvas: Canvas, block: PlotBlock, left: Float, top: Float, right: Float, bottom: Float) {
        stroke.pathEffect = null
        stroke.alpha = 255
        stroke.strokeWidth = 1f
        stroke.color = block.style.axisColorArgb
        canvas.drawRect(left, top, right, bottom, stroke)
    }

    private fun drawGrid(canvas: Canvas, color: Int, left: Float, top: Float, right: Float, bottom: Float) {
        stroke.pathEffect = null
        stroke.alpha = 255
        stroke.strokeWidth = 0.75f
        stroke.color = color
        repeat(GRID_STEPS) { step ->
            val factor = step / GRID_STEPS.toFloat()
            val x = left + (right - left) * factor
            val y = top + (bottom - top) * factor
            canvas.drawLine(x, top, x, bottom, stroke)
            canvas.drawLine(left, y, right, y, stroke)
        }
    }

    private fun drawAxisLabels(
        canvas: Canvas,
        block: PlotBlock,
        spec: PlotSpec.Curve2D,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        yMin: Double,
        yMax: Double
    ) {
        text.color = block.style.axisColorArgb
        text.textSize = 7f
        canvas.drawText(format(spec.xMin), left, bottom + 12f, text)
        canvas.drawText(format(spec.xMax), right, bottom + 12f, text)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(format(yMin), left - 4f, bottom, text)
        canvas.drawText(format(yMax), left - 4f, top + 7f, text)
        text.textAlign = Paint.Align.CENTER
        block.style.title?.takeIf { it.isNotBlank() }?.let { title ->
            text.textSize = 8f
            canvas.drawText(title, (left + right) / 2f, top - 6f, text)
        }
        text.textSize = 7f
        canvas.drawText(block.style.xLabel, (left + right) / 2f, block.height - 3f, text)
    }

    private fun drawSurface3D(canvas: Canvas, block: PlotBlock, spec: PlotSpec.Surface3D) {
        val left = PADDING_LEFT
        val top = PADDING_TOP
        val right = max(left + 1f, block.width - PADDING_RIGHT)
        val bottom = max(top + 1f, block.height - PADDING_BOTTOM)
        drawFrame(canvas, block, left, top, right, bottom)
        val xMin = spec.xValues.min()
        val xMax = spec.xValues.max()
        val yMin = spec.yValues.min()
        val yMax = spec.yValues.max()
        val zValues = spec.zValues.flatMap { row -> row.filterNotNull() }
        val zMin = zValues.minOrNull() ?: 0.0
        val zMax = zValues.maxOrNull() ?: 1.0
        val zSpan = max(1e-9, zMax - zMin)
        val xSpan = max(1e-9, xMax - xMin)
        val ySpan = max(1e-9, yMax - yMin)
        val yaw = Math.toRadians(spec.camera.yawDegrees.toDouble())
        val pitch = Math.toRadians(spec.camera.pitchDegrees.toDouble())
        val cosYaw = cos(yaw)
        val sinYaw = sin(yaw)
        val cosPitch = cos(pitch)
        val sinPitch = sin(pitch)
        fun project(x: Double, y: Double, z: Double): Triple<Float, Float, Double> {
            val nx = (x - xMin) / xSpan * 2.0 - 1.0
            val ny = (y - yMin) / ySpan * 2.0 - 1.0
            val nz = (z - zMin) / zSpan * 2.0 - 1.0
            val rx = nx * cosYaw - ny * sinYaw
            val ry = nx * sinYaw + ny * cosYaw
            val rz = nz * cosPitch - ry * sinPitch
            val depth = nz * sinPitch + ry * cosPitch
            val scaleX = (right - left) * 0.38f * spec.camera.zoom
            val scaleY = (bottom - top) * 0.42f * spec.camera.zoom
            val centerX = (left + right) / 2f
            val centerY = (top + bottom) / 2f
            return Triple(
                centerX + (rx * scaleX).toFloat(),
                centerY - (depth * scaleY).toFloat(),
                rz
            )
        }
        val surfaceStyle = spec.surfaceStyle
        fill.color = surfaceStyle.colorArgb
        fill.alpha = (surfaceStyle.opacity * 255f).toInt().coerceIn(0, 255)
        stroke.pathEffect = null
        stroke.color = surfaceStyle.colorArgb
        stroke.alpha = fill.alpha
        stroke.strokeWidth = 0.5f
        val cells = mutableListOf<SurfaceCell>()
        for (yi in 0 until spec.yValues.size - 1) {
            for (xi in 0 until spec.xValues.size - 1) {
                val z00 = spec.zValues[yi][xi] ?: continue
                val z10 = spec.zValues[yi][xi + 1] ?: continue
                val z01 = spec.zValues[yi + 1][xi] ?: continue
                val z11 = spec.zValues[yi + 1][xi + 1] ?: continue
                val p00 = project(spec.xValues[xi], spec.yValues[yi], z00)
                val p10 = project(spec.xValues[xi + 1], spec.yValues[yi], z10)
                val p01 = project(spec.xValues[xi], spec.yValues[yi + 1], z01)
                val p11 = project(spec.xValues[xi + 1], spec.yValues[yi + 1], z11)
                cells += SurfaceCell(
                    listOf(p00, p10, p11, p01),
                    (p00.third + p10.third + p01.third + p11.third) / 4.0
                )
            }
        }
        cells.sortedBy { it.depth }.forEach { cell ->
            val path = Path()
            cell.points.forEachIndexed { index, point ->
                if (index == 0) {
                    path.moveTo(point.first, point.second)
                } else {
                    path.lineTo(point.first, point.second)
                }
            }
            path.close()
            if (!surfaceStyle.wireframe) canvas.drawPath(path, fill)
            canvas.drawPath(path, stroke)
        }
        if (surfaceStyle.showAxes) {
            drawSurfaceAxes(canvas, block, spec, ::project)
        }
    }

    private fun drawSurfaceAxes(
        canvas: Canvas,
        block: PlotBlock,
        spec: PlotSpec.Surface3D,
        project: (Double, Double, Double) -> Triple<Float, Float, Double>
    ) {
        val xMin = spec.xValues.min()
        val xMax = spec.xValues.max()
        val yMin = spec.yValues.min()
        val yMax = spec.yValues.max()
        val zMin = spec.zValues.flatMap { it.filterNotNull() }.minOrNull() ?: 0.0
        stroke.color = block.style.axisColorArgb
        stroke.alpha = 255
        stroke.strokeWidth = 0.8f
        stroke.pathEffect = null
        val origin = project(xMin, yMin, zMin)
        listOf(
            project(xMax, yMin, zMin),
            project(xMin, yMax, zMin),
            project(xMin, yMin, zMin + (spec.zValues.flatten().filterNotNull().maxOrNull() ?: 1.0) - zMin)
        ).forEach { end ->
            canvas.drawLine(origin.first, origin.second, end.first, end.second, stroke)
        }
        text.color = block.style.axisColorArgb
        text.textSize = 7f
        block.style.title?.takeIf { it.isNotBlank() }?.let { title ->
            text.textSize = 8f
            canvas.drawText(title, block.width / 2f, PADDING_TOP - 6f, text)
        }
    }

    private fun dashEffect(dash: PlotDash, width: Float): DashPathEffect? = when (dash) {
        PlotDash.SOLID -> null
        PlotDash.DASHED -> DashPathEffect(floatArrayOf(width * 5f, width * 3f), 0f)
        PlotDash.DOTTED -> DashPathEffect(floatArrayOf(width * 2f, width * 2f), 0f)
    }

    private fun format(value: Double): String {
        val rounded = (value * 100.0).toLong() / 100.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }

    private data class SurfaceCell(val points: List<Triple<Float, Float, Double>>, val depth: Double)

    private const val GRID_STEPS = 4
    private const val STALE_COLOR = 0xFFEF6C00.toInt()
}
