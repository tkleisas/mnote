package dev.mnote.app.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.mnote.core.model.PageSpec
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoldenPageTest {
    @Test
    fun pageFormatsMatchTheirGoldenImages() {
        val context = InstrumentationRegistry.getInstrumentation().context
        listOf(
            "a4" to PageSpec.A4_PORTRAIT,
            "slide-16-10" to PageSpec.SLIDE_16_10,
            "slide-16-9" to PageSpec.SLIDE_16_9
        ).forEach { (name, spec) ->
            val golden = context.assets.open("golden/$name.png").use(BitmapFactory::decodeStream)
            val actual = render(spec)
            try {
                val difference = meanChannelDifference(golden, actual)
                assertTrue(
                    "Golden $name differs too much: $difference",
                    difference < 6.0
                )
            } finally {
                golden.recycle()
                actual.recycle()
            }
        }
    }

    private fun render(spec: PageSpec): Bitmap {
        val page = GoldenPageFixture.page(spec)
        val bitmap = Bitmap.createBitmap(
            spec.widthPt.toInt(),
            spec.heightPt.toInt(),
            Bitmap.Config.ARGB_8888
        )
        PageCanvasPainter.draw(Canvas(bitmap), page, scale = 1f, showMeasurements = true)
        return bitmap
    }

    private fun meanChannelDifference(first: Bitmap, second: Bitmap): Double {
        require(first.width == second.width && first.height == second.height) {
            "Golden size ${first.width}x${first.height} does not match " +
                "${second.width}x${second.height}"
        }
        var total = 0L
        for (y in 0 until first.height) {
            for (x in 0 until first.width) {
                val a = first.getPixel(x, y)
                val b = second.getPixel(x, y)
                total += abs(Color.red(a) - Color.red(b)).toLong()
                total += abs(Color.green(a) - Color.green(b)).toLong()
                total += abs(Color.blue(a) - Color.blue(b)).toLong()
            }
        }
        return total.toDouble() / (first.width * first.height * 3)
    }
}
