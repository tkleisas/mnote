@file:Suppress("MagicNumber", "LongMethod")

package dev.mnote.app.geometry

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryMath
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MM_PER_PAGE_PT
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Suppress("TooManyFunctions")
internal object GeometryRenderer {
    private const val ARROW_HEAD_ANGLE_DEGREES = 28f
    private const val ARROW_HEAD_WIDTH_FACTOR = 3.5f
    private const val MIN_ARROW_HEAD_PT = 6f
    private const val POINT_RADIUS_PT = 2.6f
    private const val LABEL_TEXT_SIZE_PT = 12f
    private const val MEASURE_TEXT_SIZE_PT = 9.5f
    private const val MEASURE_OFFSET_PT = 12f
    private const val ANGLE_ARC_MAX_RADIUS_PT = 30f
    private const val ANGLE_ARC_FRACTION = 0.25f
    private const val MEASURE_HALO_WIDTH_PT = 2.2f

    fun draw(canvas: Canvas, shape: GeometryShape, scale: Float = 1f, showMeasurements: Boolean = true) {
        canvas.save()
        canvas.scale(scale, scale)
        val stroke = strokePaint(shape.style)
        val rotatedBox = shape.rotationDegrees != 0f &&
            (shape.kind == GeometryKind.RECTANGLE || shape.kind == GeometryKind.ELLIPSE)
        if (rotatedBox) {
            val center = GeometryMath.center(shape)
            canvas.rotate(shape.rotationDegrees, center.x, center.y)
        }
        shape.style.fillColorArgb?.let { color ->
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = color
            }
            drawFill(canvas, shape, fill)
        }
        drawGeometry(canvas, shape.kind, shape.points, shape.text, stroke)
        if (rotatedBox) {
            canvas.restore()
            canvas.save()
            canvas.scale(scale, scale)
        }
        if (showMeasurements) {
            measurementLabel(shape)?.let { text ->
                drawMeasurementText(canvas, text, measurementAnchor(shape), stroke.color)
            }
        }
        canvas.restore()
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun drawDraft(
        canvas: Canvas,
        kind: GeometryKind,
        points: List<ShapePoint>,
        cursor: ShapePoint?,
        style: GeometryStyle,
        scale: Float
    ) {
        if (points.isEmpty() && cursor == null) return
        canvas.save()
        canvas.scale(scale, scale)
        val paint = strokePaint(style).apply {
            alpha = 150
            pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        }
        when (kind) {
            GeometryKind.POLYGON -> drawPolygonDraft(canvas, points, cursor, paint)

            GeometryKind.ANGLE -> drawAngleDraft(canvas, points, cursor, paint)

            GeometryKind.ARC -> drawArcDraft(canvas, points, cursor, paint)

            GeometryKind.POINT -> cursor?.let { drawPoint(canvas, it, paint) }

            GeometryKind.LABEL -> cursor?.let { drawCrosshair(canvas, it, paint) }

            else -> {
                val end = cursor ?: points.getOrNull(1) ?: return
                val start = points.firstOrNull() ?: return
                drawPreviewShape(canvas, kind, start, end, paint)
            }
        }
        draftShape(kind, points, cursor, style)?.let { shape ->
            measurementLabel(shape)?.let { text ->
                drawMeasurementText(
                    canvas = canvas,
                    text = text,
                    anchor = measurementAnchor(shape),
                    color = style.strokeColorArgb
                )
            }
        }
        canvas.restore()
    }

    @Suppress("ReturnCount")
    private fun draftShape(
        kind: GeometryKind,
        points: List<ShapePoint>,
        cursor: ShapePoint?,
        style: GeometryStyle
    ): GeometryShape? {
        val shapePoints = when (kind) {
            GeometryKind.LINE,
            GeometryKind.ARROW,
            GeometryKind.RECTANGLE,
            GeometryKind.ELLIPSE,
            GeometryKind.CIRCLE -> {
                val start = points.firstOrNull() ?: return null
                val end = cursor ?: return null
                listOf(start, end)
            }

            GeometryKind.ANGLE,
            GeometryKind.ARC -> {
                val end = cursor ?: points.getOrNull(2) ?: return null
                if (points.size < 2) return null
                listOf(points[0], points[1], end)
            }

            GeometryKind.POLYGON -> points.takeIf { it.size >= 3 }

            else -> null
        } ?: return null
        return runCatching {
            GeometryShape(
                id = ItemId("draft"),
                z = 0,
                kind = kind,
                points = shapePoints,
                style = style,
                createdAt = Instant.EPOCH
            )
        }.getOrNull()
    }

    private fun drawPreviewShape(canvas: Canvas, kind: GeometryKind, start: ShapePoint, end: ShapePoint, paint: Paint) {
        when (kind) {
            GeometryKind.LINE -> canvas.drawLine(start.x, start.y, end.x, end.y, paint)

            GeometryKind.ARROW -> drawArrow(canvas, start, end, paint)

            GeometryKind.RECTANGLE -> canvas.drawRect(rectOf(start, end), paint)

            GeometryKind.ELLIPSE -> canvas.drawOval(rectOf(start, end), paint)

            GeometryKind.CIRCLE -> {
                canvas.drawCircle(
                    start.x,
                    start.y,
                    GeometryMath.distance(start, end),
                    paint
                )
                canvas.drawLine(start.x, start.y, end.x, end.y, paint)
                drawCrosshair(canvas, start, paint)
            }

            else -> Unit
        }
    }

    private fun drawFill(canvas: Canvas, shape: GeometryShape, paint: Paint) {
        when (shape.kind) {
            GeometryKind.RECTANGLE -> canvas.drawRect(
                rectOf(shape.points[0], shape.points[1]),
                paint
            )

            GeometryKind.ELLIPSE -> canvas.drawOval(
                rectOf(shape.points[0], shape.points[1]),
                paint
            )

            GeometryKind.CIRCLE -> canvas.drawCircle(
                shape.points[0].x,
                shape.points[0].y,
                GeometryMath.distance(shape.points[0], shape.points[1]),
                paint
            )

            GeometryKind.POLYGON -> canvas.drawPath(polygonPath(shape.points, close = true), paint)

            else -> Unit
        }
    }

    private fun drawGeometry(
        canvas: Canvas,
        kind: GeometryKind,
        points: List<ShapePoint>,
        text: String?,
        paint: Paint
    ) {
        when (kind) {
            GeometryKind.LINE -> canvas.drawLine(
                points[0].x,
                points[0].y,
                points[1].x,
                points[1].y,
                paint
            )

            GeometryKind.ARROW -> drawArrow(canvas, points[0], points[1], paint)

            GeometryKind.RECTANGLE -> canvas.drawRect(rectOf(points[0], points[1]), paint)

            GeometryKind.ELLIPSE -> canvas.drawOval(rectOf(points[0], points[1]), paint)

            GeometryKind.CIRCLE -> canvas.drawCircle(
                points[0].x,
                points[0].y,
                GeometryMath.distance(points[0], points[1]),
                paint
            )

            GeometryKind.POLYGON -> canvas.drawPath(polygonPath(points, close = true), paint)

            GeometryKind.ARC -> drawArc(canvas, points, paint)

            GeometryKind.ANGLE -> drawAngle(canvas, points, paint)

            GeometryKind.POINT -> drawPoint(canvas, points[0], paint)

            GeometryKind.LABEL -> text?.let {
                drawLabelText(canvas, points[0], it, paint.color)
            }
        }
    }

    private fun drawArrow(canvas: Canvas, start: ShapePoint, end: ShapePoint, paint: Paint) {
        canvas.drawLine(start.x, start.y, end.x, end.y, paint)
        val length = GeometryMath.distance(start, end)
        if (length <= 0f) return
        val angle = GeometryMath.segmentAngleDegrees(start, end)
        val headLength = max(MIN_ARROW_HEAD_PT, paint.strokeWidth * ARROW_HEAD_WIDTH_FACTOR)
            .coerceAtMost(length * 0.6f)
        val left = pointAt(end, angle + 180f - ARROW_HEAD_ANGLE_DEGREES, headLength)
        val right = pointAt(end, angle + 180f + ARROW_HEAD_ANGLE_DEGREES, headLength)
        val head = Path().apply {
            moveTo(end.x, end.y)
            lineTo(left.x, left.y)
            lineTo(right.x, right.y)
            close()
        }
        val fill = Paint(paint).apply {
            style = Paint.Style.FILL
            pathEffect = null
            alpha = 255
        }
        canvas.drawPath(head, fill)
    }

    private fun drawAngle(canvas: Canvas, points: List<ShapePoint>, paint: Paint) {
        val vertex = points[1]
        canvas.drawLine(vertex.x, vertex.y, points[0].x, points[0].y, paint)
        canvas.drawLine(vertex.x, vertex.y, points[2].x, points[2].y, paint)
        val firstLength = GeometryMath.distance(vertex, points[0])
        val secondLength = GeometryMath.distance(vertex, points[2])
        val radius = min(
            ANGLE_ARC_MAX_RADIUS_PT,
            min(firstLength, secondLength) * ANGLE_ARC_FRACTION
        )
        if (radius <= 0f) return
        val startAngle = GeometryMath.segmentAngleDegrees(vertex, points[0])
        val endAngle = GeometryMath.segmentAngleDegrees(vertex, points[2])
        val sweep = shortestSweep(startAngle, endAngle)
        val arcPaint = Paint(paint).apply {
            strokeWidth = paint.strokeWidth * 0.8f
            pathEffect = null
        }
        canvas.drawArc(
            RectF(
                vertex.x - radius,
                vertex.y - radius,
                vertex.x + radius,
                vertex.y + radius
            ),
            startAngle,
            sweep,
            false,
            arcPaint
        )
    }

    private fun drawArc(canvas: Canvas, points: List<ShapePoint>, paint: Paint) {
        val center = points[0]
        val radius = GeometryMath.distance(center, points[1])
        canvas.drawArc(
            RectF(
                center.x - radius,
                center.y - radius,
                center.x + radius,
                center.y + radius
            ),
            GeometryMath.arcStartDegrees(points),
            GeometryMath.arcSweepDegrees(points),
            false,
            paint
        )
    }

    private fun drawPoint(canvas: Canvas, point: ShapePoint, paint: Paint) {
        val fill = Paint(paint).apply {
            style = Paint.Style.FILL
            pathEffect = null
            alpha = 255
        }
        canvas.drawCircle(point.x, point.y, POINT_RADIUS_PT, fill)
    }

    private fun drawLabelText(canvas: Canvas, anchor: ShapePoint, text: String, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = LABEL_TEXT_SIZE_PT
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
        val baseline = anchor.y + LABEL_TEXT_SIZE_PT / 3f
        canvas.drawText(text, anchor.x, baseline, paint)
    }

    private fun drawMeasurementText(canvas: Canvas, text: String, anchor: ShapePoint, color: Int) {
        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = MEASURE_HALO_WIDTH_PT
            this.color = Color.WHITE
            textSize = MEASURE_TEXT_SIZE_PT
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = MEASURE_TEXT_SIZE_PT
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        }
        canvas.drawText(text, anchor.x, anchor.y, halo)
        canvas.drawText(text, anchor.x, anchor.y, paint)
    }

    private fun drawPolygonDraft(canvas: Canvas, points: List<ShapePoint>, cursor: ShapePoint?, paint: Paint) {
        if (points.isNotEmpty()) {
            val preview = points + listOfNotNull(cursor)
            canvas.drawPath(polygonPath(preview, close = false), paint)
            points.forEach { drawPoint(canvas, it, paint) }
            if (points.size >= 3) {
                drawCrosshair(canvas, points.first(), paint)
            }
        }
    }

    private fun drawAngleDraft(canvas: Canvas, points: List<ShapePoint>, cursor: ShapePoint?, paint: Paint) {
        val vertex = points.firstOrNull() ?: return
        drawPoint(canvas, vertex, paint)
        val first = points.getOrNull(1)
        val second = points.getOrNull(2) ?: cursor
        if (first != null) {
            canvas.drawLine(vertex.x, vertex.y, first.x, first.y, paint)
        }
        if (second != null) {
            canvas.drawLine(vertex.x, vertex.y, second.x, second.y, paint)
        }
    }

    private fun drawArcDraft(canvas: Canvas, points: List<ShapePoint>, cursor: ShapePoint?, paint: Paint) {
        val center = points.firstOrNull() ?: return
        drawPoint(canvas, center, paint)
        val start = points.getOrNull(1)
        val end = cursor ?: points.getOrNull(2)
        if (start == null || end == null) {
            if (start != null) {
                canvas.drawLine(center.x, center.y, start.x, start.y, paint)
            }
            return
        }
        val radius = GeometryMath.distance(center, start)
        val draftPoints = listOf(center, start, end)
        canvas.drawArc(
            RectF(center.x - radius, center.y - radius, center.x + radius, center.y + radius),
            GeometryMath.arcStartDegrees(draftPoints),
            GeometryMath.arcSweepDegrees(draftPoints),
            false,
            paint
        )
    }

    private fun drawCrosshair(canvas: Canvas, point: ShapePoint, paint: Paint) {
        val radius = 5f
        canvas.drawLine(point.x - radius, point.y, point.x + radius, point.y, paint)
        canvas.drawLine(point.x, point.y - radius, point.x, point.y + radius, paint)
    }

    private fun measurementLabel(shape: GeometryShape): String? = when (shape.kind) {
        GeometryKind.LINE,
        GeometryKind.ARROW -> {
            val length = GeometryMath.distance(shape.points[0], shape.points[1]) *
                MM_PER_PAGE_PT
            val angle = GeometryMath.segmentAngleDegrees(shape.points[0], shape.points[1])
            "${format(length)} mm · ${format(angle)}°"
        }

        GeometryKind.RECTANGLE,
        GeometryKind.ELLIPSE -> {
            val bounds = GeometryMath.bounds(shape)
            "${format(bounds.width * MM_PER_PAGE_PT)} × " +
                "${format(bounds.height * MM_PER_PAGE_PT)} mm"
        }

        GeometryKind.CIRCLE -> {
            val radius = GeometryMath.distance(shape.points[0], shape.points[1]) *
                MM_PER_PAGE_PT
            "r = ${format(radius)} mm"
        }

        GeometryKind.ARC -> {
            val radius = GeometryMath.distance(shape.points[0], shape.points[1]) *
                MM_PER_PAGE_PT
            "r = ${format(radius)} mm · ${format(GeometryMath.arcSweepDegrees(shape.points))}°"
        }

        GeometryKind.ANGLE -> "${format(
            GeometryMath.angleDegrees(
                shape.points[1],
                shape.points[0],
                shape.points[2]
            )
        )}°"

        GeometryKind.POLYGON -> {
            val perimeter = GeometryMath.segments(shape).sumOf {
                GeometryMath.distance(it.start, it.end).toDouble()
            }.toFloat() * MM_PER_PAGE_PT
            "P = ${format(perimeter)} mm"
        }

        GeometryKind.POINT,
        GeometryKind.LABEL -> null
    }

    private fun measurementAnchor(shape: GeometryShape): ShapePoint = when (shape.kind) {
        GeometryKind.LINE,
        GeometryKind.ARROW -> {
            val start = shape.points[0]
            val end = shape.points[1]
            val middle = ShapePoint((start.x + end.x) / 2f, (start.y + end.y) / 2f)
            val length = GeometryMath.distance(start, end)
            if (length <= 0f) {
                middle
            } else {
                val nx = -(end.y - start.y) / length
                val ny = (end.x - start.x) / length
                ShapePoint(
                    middle.x + nx * MEASURE_OFFSET_PT,
                    middle.y + ny * MEASURE_OFFSET_PT
                )
            }
        }

        GeometryKind.RECTANGLE,
        GeometryKind.ELLIPSE -> {
            val bounds = GeometryMath.bounds(shape)
            ShapePoint(bounds.centerX, bounds.top - MEASURE_OFFSET_PT / 2f)
        }

        GeometryKind.CIRCLE,
        GeometryKind.ARC -> {
            val radius = GeometryMath.distance(shape.points[0], shape.points[1])
            ShapePoint(shape.points[0].x, shape.points[0].y - radius - MEASURE_OFFSET_PT / 2f)
        }

        GeometryKind.ANGLE -> ShapePoint(
            shape.points[1].x + MEASURE_OFFSET_PT,
            shape.points[1].y - MEASURE_OFFSET_PT
        )

        GeometryKind.POLYGON -> {
            val bounds = GeometryMath.bounds(shape)
            ShapePoint(bounds.centerX, bounds.top - MEASURE_OFFSET_PT / 2f)
        }

        GeometryKind.POINT,
        GeometryKind.LABEL -> shape.points[0]
    }

    private fun strokePaint(geometryStyle: GeometryStyle): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = geometryStyle.strokeColorArgb
        strokeWidth = geometryStyle.strokeWidthPt
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun polygonPath(points: List<ShapePoint>, close: Boolean): Path = Path().apply {
        if (points.isEmpty()) return@apply
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        if (close) close()
    }

    private fun rectOf(first: ShapePoint, second: ShapePoint): RectF = RectF(
        min(first.x, second.x),
        min(first.y, second.y),
        max(first.x, second.x),
        max(first.y, second.y)
    )

    private fun pointAt(origin: ShapePoint, degrees: Float, distance: Float): ShapePoint {
        val radians = Math.toRadians(degrees.toDouble())
        return ShapePoint(
            origin.x + cos(radians).toFloat() * distance,
            origin.y + sin(radians).toFloat() * distance
        )
    }

    private fun shortestSweep(startDegrees: Float, endDegrees: Float): Float {
        var sweep = endDegrees - startDegrees
        while (sweep > 180f) sweep -= 360f
        while (sweep < -180f) sweep += 360f
        return sweep
    }

    private fun format(value: Float): String = String.format(Locale.getDefault(), "%.1f", value)
}
