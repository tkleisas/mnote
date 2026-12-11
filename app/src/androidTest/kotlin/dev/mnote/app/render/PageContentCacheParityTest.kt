package dev.mnote.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.ink.brush.InputToolType
import androidx.ink.storage.encode
import androidx.ink.strokes.MutableStrokeInputBatch
import dev.mnote.app.ui.editor.ink.PageContentCache
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSpec
import dev.mnote.core.model.PageTemplate
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.ShapePoint
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.math.ceil
import org.junit.Assert.assertTrue
import org.junit.Test

class PageContentCacheParityTest {
    @Test
    fun cachedEditorContentMatchesTheSharedPainter() {
        val page = mixedPage()
        val scale = 2f
        val expected = renderPainter(page, scale)
        val actual = renderCache(page, scale, historyRevision = 1)
        try {
            assertTrue("Cache output differs from the shared painter", expected.sameAs(actual))
        } finally {
            expected.recycle()
            actual.recycle()
        }
    }

    @Test
    fun cacheRebuildsWhenTheZoomChanges() {
        val page = mixedPage()
        val cache = PageContentCache()
        try {
            val first = renderCache(page, scale = 1f, historyRevision = 1, cache = cache)
            first.recycle()

            val expected = renderPainter(page, scale = 3f)
            val actual = renderCache(page, scale = 3f, historyRevision = 1, cache = cache)
            try {
                assertTrue("Cache output differs after a zoom change", expected.sameAs(actual))
            } finally {
                expected.recycle()
                actual.recycle()
            }
        } finally {
            cache.dispose()
        }
    }

    @Test
    fun cacheRebuildsAfterEraseAndUndo() {
        val page = mixedPage()
        val cache = PageContentCache()
        try {
            renderCache(page, scale = 2f, historyRevision = 1, cache = cache).recycle()

            val erased = page.copy(inkStrokes = emptyList())
            val erasedExpected = renderPainter(erased, scale = 2f)
            val erasedActual = renderCache(erased, scale = 2f, historyRevision = 2, cache = cache)
            try {
                assertTrue("Cache output differs after an erase", erasedExpected.sameAs(erasedActual))
            } finally {
                erasedExpected.recycle()
                erasedActual.recycle()
            }

            val restoredExpected = renderPainter(page, scale = 2f)
            val restoredActual = renderCache(page, scale = 2f, historyRevision = 3, cache = cache)
            try {
                assertTrue("Cache output differs after undo", restoredExpected.sameAs(restoredActual))
            } finally {
                restoredExpected.recycle()
                restoredActual.recycle()
            }
        } finally {
            cache.dispose()
        }
    }

    private fun renderPainter(page: Page, scale: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(
            ceil(page.spec.widthPt * scale).toInt(),
            ceil(page.spec.heightPt * scale).toInt(),
            Bitmap.Config.ARGB_8888
        )
        PageCanvasPainter.draw(Canvas(bitmap), page, scale, showMeasurements = true)
        return bitmap
    }

    private fun renderCache(page: Page, scale: Float, historyRevision: Int, cache: PageContentCache? = null): Bitmap {
        val active = cache ?: PageContentCache()
        try {
            val decoded = page.inkStrokes.mapNotNull { stroke ->
                stroke.toInkStroke()?.let { stroke.id to it }
            }.toMap()
            active.ensure(
                page = page,
                pageScale = scale,
                historyRevision = historyRevision,
                signature = page.hashCode(),
                showMeasurements = true,
                excludedShapeIds = emptySet(),
                excludedMathIds = emptySet(),
                excludedImageIds = emptySet(),
                excludedPlotIds = emptySet(),
                decodedStrokes = decoded,
                strokes = decoded.values.toList(),
                persistedCount = decoded.size
            )
            val bitmap = Bitmap.createBitmap(
                ceil(page.spec.widthPt * scale).toInt(),
                ceil(page.spec.heightPt * scale).toInt(),
                Bitmap.Config.ARGB_8888
            )
            active.draw(Canvas(bitmap))
            return bitmap
        } finally {
            if (cache == null) active.dispose()
        }
    }

    private fun mixedPage(): Page {
        val now = Instant.EPOCH
        val png = testPng()
        val ink = InkStroke(
            id = ItemId("ink"),
            z = 1,
            input = encodedLine(),
            brush = BrushSpec(
                colorArgb = Color.BLACK,
                sizePt = 6f,
                epsilon = 0.1f
            ),
            createdAt = now
        )
        return Page(
            id = PageId("page"),
            notebookId = NotebookId("notebook"),
            position = 0,
            spec = PageSpec(400f, 300f),
            background = PageTemplate.BLANK,
            notes = "",
            inkStrokes = listOf(ink),
            mathBlocks = listOf(
                MathBlock(
                    id = ItemId("math"),
                    z = 3,
                    x = 200f,
                    y = 20f,
                    width = 150f,
                    height = 60f,
                    latex = "x^2",
                    svg = "<svg width=\"150\" height=\"60\"><rect width=\"150\" height=\"60\" fill=\"#1565c0\"/></svg>",
                    svgWidth = 150f,
                    svgHeight = 60f,
                    createdAt = now
                )
            ),
            shapes = listOf(
                GeometryShape(
                    id = ItemId("shape"),
                    z = 2,
                    kind = GeometryKind.RECTANGLE,
                    points = listOf(ShapePoint(10f, 10f), ShapePoint(120f, 80f)),
                    style = GeometryStyle(
                        strokeColorArgb = Color.RED,
                        strokeWidthPt = 3f
                    ),
                    createdAt = now
                )
            ),
            images = listOf(
                ImageBlock(
                    id = ItemId("image"),
                    z = 0,
                    x = 20f,
                    y = 100f,
                    width = 80f,
                    height = 80f,
                    png = png,
                    createdAt = now
                )
            ),
            plots = listOf(
                PlotBlock(
                    id = ItemId("plot"),
                    z = 4,
                    x = 120f,
                    y = 100f,
                    width = 100f,
                    height = 70f,
                    spec = PlotSpec.Curve2D(
                        expressionLatex = "x",
                        xMin = 0.0,
                        xMax = 1.0,
                        series = listOf(
                            PlotCurve2D(
                                label = "x",
                                points = listOf(
                                    PlotPoint2D(0.0, 0.0),
                                    PlotPoint2D(1.0, 1.0)
                                ),
                                style = PlotSeriesStyle(
                                    colorArgb = Color.RED,
                                    widthPt = 2f
                                )
                            )
                        )
                    ),
                    style = PlotStyle(),
                    createdAt = now
                )
            )
        )
    }

    private fun encodedLine(): ByteArray {
        val batch = MutableStrokeInputBatch()
        listOf(20f, 60f, 100f, 140f, 180f).forEachIndexed { index, x ->
            batch.add(InputToolType.STYLUS, x, 50f, index.toLong())
        }
        return ByteArrayOutputStream().use { output ->
            batch.encode(output)
            output.toByteArray()
        }
    }

    private fun testPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.GREEN)
            return ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
