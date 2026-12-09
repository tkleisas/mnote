package dev.mnote.app.geometry

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.ShapePoint
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeometryRendererTest {
    private val style = GeometryStyle(
        strokeColorArgb = Color.BLACK,
        strokeWidthPt = 2f
    )

    private fun shape(
        kind: GeometryKind,
        points: List<ShapePoint>,
        text: String? = null,
        shapeStyle: GeometryStyle = style
    ) = GeometryShape(
        id = ItemId("shape"),
        z = 0,
        kind = kind,
        points = points,
        style = shapeStyle,
        text = text,
        createdAt = Instant.EPOCH
    )

    @Test
    fun lineAndArrowAreDrawnAsStrokes() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val line = shape(
            GeometryKind.LINE,
            listOf(ShapePoint(10f, 50f), ShapePoint(90f, 50f))
        )

        GeometryRenderer.draw(Canvas(bitmap), line, scale = 1f)

        assertEquals(Color.BLACK, bitmap.getPixel(50, 50))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(50, 20))
    }

    @Test
    fun closedShapesHonourTheirFillColour() {
        val bitmap = Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888)
        val rectangle = shape(
            GeometryKind.RECTANGLE,
            listOf(ShapePoint(10f, 10f), ShapePoint(110f, 90f)),
            shapeStyle = style.copy(fillColorArgb = 0x33000000)
        )

        GeometryRenderer.draw(Canvas(bitmap), rectangle, scale = 1f)

        assertTrue(Color.alpha(bitmap.getPixel(60, 50)) > 0)
        assertEquals(Color.BLACK, bitmap.getPixel(10, 50))
    }

    @Test
    fun circlesArcsAnglesAndPointsAreDrawn() {
        val bitmap = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val circle = shape(
            GeometryKind.CIRCLE,
            listOf(ShapePoint(40f, 40f), ShapePoint(70f, 40f))
        )
        val arc = shape(
            GeometryKind.ARC,
            listOf(ShapePoint(120f, 40f), ShapePoint(150f, 40f), ShapePoint(120f, 70f))
        )
        val angle = shape(
            GeometryKind.ANGLE,
            listOf(ShapePoint(40f, 120f), ShapePoint(20f, 140f), ShapePoint(40f, 155f))
        )
        val point = shape(GeometryKind.POINT, listOf(ShapePoint(80f, 80f)))

        listOf(circle, arc, angle, point).forEach {
            GeometryRenderer.draw(canvas, it, scale = 1f)
        }

        assertTrue(Color.alpha(bitmap.getPixel(70, 40)) > 0)
        assertTrue(Color.alpha(bitmap.getPixel(150, 40)) > 0)
        assertTrue(Color.alpha(bitmap.getPixel(80, 80)) > 0)
    }

    @Test
    fun labelsRenderTextAtTheAnchor() {
        val bitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val label = shape(
            GeometryKind.LABEL,
            listOf(ShapePoint(60f, 30f)),
            text = "A"
        )

        GeometryRenderer.draw(Canvas(bitmap), label, scale = 1f)

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(pixels.any { Color.alpha(it) > 0 })
    }

    @Test
    fun scaleMultipliesThePagePosition() {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val line = shape(
            GeometryKind.LINE,
            listOf(ShapePoint(10f, 50f), ShapePoint(80f, 50f))
        )

        GeometryRenderer.draw(Canvas(bitmap), line, scale = 2f)

        assertEquals(Color.BLACK, bitmap.getPixel(90, 100))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(5, 5))
    }

    @Test
    fun draftShapesRenderPartialConstructionState() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        GeometryRenderer.drawDraft(
            canvas = canvas,
            kind = GeometryKind.POLYGON,
            points = listOf(ShapePoint(10f, 10f), ShapePoint(80f, 10f)),
            cursor = ShapePoint(80f, 80f),
            style = style,
            scale = 1f
        )

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(pixels.any { Color.alpha(it) > 0 })
    }
}
