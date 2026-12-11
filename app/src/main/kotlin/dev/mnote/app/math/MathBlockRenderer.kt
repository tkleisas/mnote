@file:Suppress("MagicNumber")

package dev.mnote.app.math

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import androidx.core.graphics.PathParser
import dev.mnote.core.model.MathBlock
import java.io.StringReader
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

private data class MathLine(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val color: Int,
    val strokeWidth: Float
)

private data class ParsedMath(
    val filledPaths: List<Pair<Path, Int>>,
    val strokedPaths: List<Triple<Path, Int, Float>>,
    val lines: List<MathLine>
)

private object MathSvgCache {
    private val cache = LruCache<String, ParsedMath>(32)

    fun get(svg: String): ParsedMath = cache.get(svg) ?: parse(svg).also { cache.put(svg, it) }
}

object MathBlockRenderer {
    fun draw(canvas: Canvas, block: MathBlock, scale: Float, tintArgb: Int? = null) {
        if (!block.hasValidGeometry()) return
        val parsed = MathSvgCache.get(block.svg)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        canvas.save()
        canvas.translate(
            (block.x + block.width / 2f) * scale,
            (block.y + block.height / 2f) * scale
        )
        canvas.rotate(block.rotationDegrees)
        canvas.translate(-block.width * scale / 2f, -block.height * scale / 2f)
        canvas.scale(
            block.width * scale / block.svgWidth,
            block.height * scale / block.svgHeight
        )
        canvas.clipRect(0f, 0f, block.svgWidth, block.svgHeight)
        parsed.filledPaths.forEach { (path, color) ->
            fill.color = tintArgb ?: color
            canvas.drawPath(path, fill)
        }
        parsed.strokedPaths.forEach { (path, color, width) ->
            stroke.color = tintArgb ?: color
            stroke.strokeWidth = width
            canvas.drawPath(path, stroke)
        }
        parsed.lines.forEach { line ->
            stroke.color = tintArgb ?: line.color
            stroke.strokeWidth = line.strokeWidth
            canvas.drawLine(line.x1, line.y1, line.x2, line.y2, stroke)
        }
        canvas.restore()
    }

    private fun MathBlock.hasValidGeometry(): Boolean = width > 0f && height > 0f && svgWidth > 0f && svgHeight > 0f
}

private fun parse(svg: String): ParsedMath {
    val filled = mutableListOf<Pair<Path, Int>>()
    val stroked = mutableListOf<Triple<Path, Int, Float>>()
    val lines = mutableListOf<MathLine>()
    val parser = XmlPullParserFactory.newInstance().newPullParser()
    parser.setInput(StringReader(svg))

    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType == XmlPullParser.START_TAG) {
            when (parser.name) {
                "path" -> parsePath(parser, filled, stroked)
                "line" -> parseLine(parser)?.let(lines::add)
            }
        }
        parser.next()
    }
    return ParsedMath(filled, stroked, lines)
}

private fun parsePath(
    parser: XmlPullParser,
    filled: MutableList<Pair<Path, Int>>,
    stroked: MutableList<Triple<Path, Int, Float>>
) {
    val path = parser.getAttributeValue(null, "d")
        ?.let { PathParser.createPathFromPathData(it) }
        ?: return
    parseMatrix(parser.getAttributeValue(null, "transform"))?.let(path::transform)
    val fill = parser.getAttributeValue(null, "fill")
    if (fill != null && fill != "none") {
        filled += path to parseColor(fill)
    }
    val stroke = parser.getAttributeValue(null, "stroke")
    if (stroke != null && stroke != "none") {
        stroked += Triple(
            path,
            parseColor(stroke),
            parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull() ?: 1f
        )
    }
}

private fun parseLine(parser: XmlPullParser): MathLine? {
    val coordinates = listOf("x1", "y1", "x2", "y2")
        .map { parser.getAttributeValue(null, it)?.toFloatOrNull() }
    if (coordinates.any { it == null }) return null
    val x1 = coordinates[0]!!
    val y1 = coordinates[1]!!
    val x2 = coordinates[2]!!
    val y2 = coordinates[3]!!
    val color = parser.getAttributeValue(null, "stroke")
        ?.takeIf { it != "none" }
        ?.let(::parseColor)
        ?: Color.BLACK
    val width = parser.getAttributeValue(null, "stroke-width")?.toFloatOrNull() ?: 1f
    val transform = parseMatrix(parser.getAttributeValue(null, "transform"))
    return if (transform == null) {
        MathLine(x1, y1, x2, y2, color, width)
    } else {
        val points = floatArrayOf(x1, y1, x2, y2)
        transform.mapPoints(points)
        MathLine(points[0], points[1], points[2], points[3], color, width)
    }
}

private fun parseMatrix(value: String?): Matrix? {
    if (value == null) return null
    val numbers = Regex("-?\\d+(?:\\.\\d+)?")
        .findAll(value)
        .mapNotNull { it.value.toFloatOrNull() }
        .toList()
    return if (numbers.size == 6) {
        Matrix().apply {
            setValues(
                floatArrayOf(
                    numbers[0], numbers[2], numbers[4],
                    numbers[1], numbers[3], numbers[5],
                    0f, 0f, 1f
                )
            )
        }
    } else {
        null
    }
}

private fun parseColor(value: String): Int = runCatching { Color.parseColor(value) }
    .getOrDefault(Color.BLACK)
