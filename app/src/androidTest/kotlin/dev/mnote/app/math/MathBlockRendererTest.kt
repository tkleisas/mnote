package dev.mnote.app.math

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathBlockRendererTest {
    private fun block(svg: String) = MathBlock(
        id = ItemId("math-1"),
        z = 0,
        x = 20f,
        y = 10f,
        width = 40f,
        height = 40f,
        latex = "x",
        svg = svg,
        svgWidth = 40f,
        svgHeight = 40f,
        createdAt = Instant.EPOCH
    )

    @Test
    fun svgPathIsDrawnAtTheBlockPositionAndClippedToItsBounds() {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        val svg = """
            <svg width="40" height="40">
              <path d="M0,0 L80,0 L80,40 L0,40 Z" fill="#000000"/>
            </svg>
        """.trimIndent()

        MathBlockRenderer.draw(Canvas(bitmap), block(svg), scale = 1f)

        assertEquals(Color.BLACK, bitmap.getPixel(40, 20))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(70, 20))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(10, 20))
    }

    @Test
    fun scaleMovesAndScalesTheBlockInPagePoints() {
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        val svg = """
            <svg width="40" height="40">
              <path d="M0,0 L40,0 L40,40 L0,40 Z" fill="#000000"/>
            </svg>
        """.trimIndent()

        MathBlockRenderer.draw(Canvas(bitmap), block(svg), scale = 2f)

        assertEquals(Color.BLACK, bitmap.getPixel(60, 40))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(30, 10))
    }

    @Test
    fun rotationUsesTheBlockCenter() {
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        val svg = """
            <svg width="80" height="20">
              <path d="M0,0 L80,0 L80,20 L0,20 Z" fill="#000000"/>
            </svg>
        """.trimIndent()
        val rotated = block(svg).copy(
            x = 20f,
            y = 30f,
            width = 80f,
            height = 20f,
            rotationDegrees = 90f
        )

        MathBlockRenderer.draw(Canvas(bitmap), rotated, scale = 1f)

        assertEquals(Color.BLACK, bitmap.getPixel(60, 20))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(90, 40))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(40, 40))
    }

    @Test
    fun svgLineElementsAreDrawnAsStrokes() {
        val bitmap = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        val svg = """
            <svg width="40" height="40">
              <line x1="0" y1="20" x2="40" y2="20" stroke="#000000" stroke-width="4"/>
            </svg>
        """.trimIndent()
        val lineBlock = block(svg).copy(x = 0f, y = 0f, width = 80f, height = 80f)

        MathBlockRenderer.draw(Canvas(bitmap), lineBlock, scale = 1f)

        assertEquals(Color.BLACK, bitmap.getPixel(20, 40))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(20, 10))
    }
}
