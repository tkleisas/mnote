@file:Suppress("MagicNumber")

package dev.mnote.app.perf

import android.util.Log
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.app.ui.editor.ink.PageContentCache
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import java.io.ByteArrayOutputStream
import java.time.Instant

object InkPageBenchmark {
    data class Result(
        val strokes: Int,
        val decodeMillis: Long,
        val cacheMillis: Long,
        val totalMillis: Long,
        val bitmap: String
    )

    fun run(strokeCount: Int = STROKE_COUNT, scale: Float = SCALE): Result {
        val spec = PageSpec.SLIDE_16_10
        val page = benchmarkPage(strokeCount, spec)
        val (decoded, decodeMillis) = measure {
            page.inkStrokes.mapNotNull { it.toInkStroke() }
        }
        val decodedById = page.inkStrokes.mapNotNull { stroke ->
            stroke.toInkStroke()?.let { stroke.id to it }
        }.toMap()
        val cache = PageContentCache()
        try {
            val started = System.nanoTime()
            cache.ensure(
                page = page,
                pageScale = scale,
                historyRevision = 0,
                signature = page.hashCode(),
                showMeasurements = true,
                excludedShapeIds = emptySet(),
                excludedMathIds = emptySet(),
                excludedImageIds = emptySet(),
                excludedPlotIds = emptySet(),
                decodedStrokes = decodedById,
                strokes = decoded,
                persistedCount = decoded.size
            )
            val cacheMillis = (System.nanoTime() - started) / NANOS_PER_MILLI
            val result = Result(
                strokes = strokeCount,
                decodeMillis = decodeMillis,
                cacheMillis = cacheMillis,
                totalMillis = decodeMillis + cacheMillis,
                bitmap = "${pageWidth(spec, scale)}x${pageHeight(spec, scale)}"
            )
            Log.i(
                "MnoteBenchmark",
                "${result.strokes} strokes ${result.bitmap}: decode ${result.decodeMillis} ms, " +
                    "cache ${result.cacheMillis} ms, total ${result.totalMillis} ms"
            )
            return result
        } finally {
            cache.dispose()
        }
    }

    private fun benchmarkPage(strokeCount: Int, spec: PageSpec): Page = Page(
        id = PageId("benchmark-page"),
        notebookId = NotebookId("benchmark-notebook"),
        position = 0,
        spec = spec,
        background = PageTemplate.DOTTED,
        notes = "",
        inkStrokes = List(strokeCount) { index -> syntheticStroke(index, spec) }
    )

    private fun <T> measure(block: () -> T): Pair<T, Long> {
        val started = System.nanoTime()
        val value = block()
        return value to (System.nanoTime() - started) / NANOS_PER_MILLI
    }

    private fun pageWidth(spec: PageSpec, scale: Float): Int =
        kotlin.math.ceil(spec.widthPt * scale).toInt().coerceAtLeast(1)

    private fun pageHeight(spec: PageSpec, scale: Float): Int =
        kotlin.math.ceil(spec.heightPt * scale).toInt().coerceAtLeast(1)

    private fun syntheticStroke(index: Int, spec: PageSpec): InkStroke {
        val batch = MutableStrokeInputBatch()
        val row = index / COLUMNS
        val column = index % COLUMNS
        val baseX = spec.widthPt * (0.05f + 0.09f * column)
        val baseY = spec.heightPt * ((row % ROWS) + 1f) / (ROWS + 1f)
        repeat(POINTS_PER_STROKE) { point ->
            batch.add(
                InputToolType.STYLUS,
                baseX + point * 2.5f,
                baseY + (point % 3) * 1.5f,
                point.toLong()
            )
        }
        val output = ByteArrayOutputStream()
        batch.encode(output)
        return InkStroke(
            id = ItemId("benchmark-stroke-$index"),
            z = index,
            input = output.toByteArray(),
            brush = BrushSpec(),
            createdAt = Instant.EPOCH
        )
    }

    private const val STROKE_COUNT = 1_000
    private const val SCALE = 2f
    private const val ROWS = 100
    private const val COLUMNS = 10
    private const val POINTS_PER_STROKE = 12
    private const val NANOS_PER_MILLI = 1_000_000L
}
