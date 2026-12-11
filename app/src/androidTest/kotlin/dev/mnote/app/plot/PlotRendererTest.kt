package dev.mnote.app.plot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlotRendererTest {
    @Test
    fun drawsAVisibleTwoDimensionalCurve() {
        val bitmap = Bitmap.createBitmap(220, 160, Bitmap.Config.ARGB_8888)
        val plot = PlotBlock(
            id = ItemId("plot-2d"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 200f,
            height = 140f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "x",
                xMin = 0.0,
                xMax = 1.0,
                series = listOf(
                    PlotCurve2D(
                        label = "x",
                        points = (0..20).map { step ->
                            val value = step / 20.0
                            PlotPoint2D(value, value)
                        },
                        style = PlotSeriesStyle(
                            colorArgb = Color.RED,
                            widthPt = 3f
                        )
                    )
                )
            ),
            style = PlotStyle(),
            createdAt = Instant.EPOCH
        )

        PlotRenderer.draw(Canvas(bitmap), plot, scale = 1f)

        assertTrue(bitmap.containsColor(Color.RED))
    }

    @Test
    fun drawsAProjectedThreeDimensionalSurface() {
        val bitmap = Bitmap.createBitmap(220, 160, Bitmap.Config.ARGB_8888)
        val plot = PlotBlock(
            id = ItemId("plot-3d"),
            z = 0,
            x = 0f,
            y = 0f,
            width = 200f,
            height = 140f,
            spec = PlotSpec.Surface3D(
                expressionLatex = "x^2+y^2",
                xValues = listOf(-1.0, 0.0, 1.0),
                yValues = listOf(-1.0, 0.0, 1.0),
                zValues = listOf(
                    listOf(2.0, 1.0, 2.0),
                    listOf(1.0, 0.0, 1.0),
                    listOf(2.0, 1.0, 2.0)
                )
            ),
            style = PlotStyle(),
            createdAt = Instant.EPOCH
        )

        PlotRenderer.draw(Canvas(bitmap), plot, scale = 1f)

        assertTrue(bitmap.hasOpaquePixel())
    }

    private fun Bitmap.hasOpaquePixel(): Boolean {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (getPixel(x, y) != 0) return true
            }
        }
        return false
    }

    private fun Bitmap.containsColor(color: Int): Boolean {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (getPixel(x, y) == color) return true
            }
        }
        return false
    }
}
