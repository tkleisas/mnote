package dev.mnote.app.math

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hrm.latex.renderer.export.SvgExportConfig
import com.hrm.latex.renderer.export.SvgTextMode
import com.hrm.latex.renderer.export.rememberLatexExporter
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathGreekExportTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun greekTextAndSymbolsExportToVectorPaths() {
        var svg by mutableStateOf<String?>(null)
        var width by mutableIntStateOf(0)
        var height by mutableIntStateOf(0)
        val config = LatexConfig(
            fontSize = 20.sp,
            theme = LatexTheme.light(),
            accessibilityEnabled = true
        )

        composeTestRule.setContent {
            val exporter = rememberLatexExporter(config)
            LaunchedEffect(Unit) {
                val exported = withContext(Dispatchers.Default) {
                    exporter.exportSvg(
                        "\\text{Ελληνικά: } \\alpha^2+\\beta^2=\\gamma^2",
                        config,
                        SvgExportConfig(
                            scale = 1f,
                            transparentBackground = true,
                            textMode = SvgTextMode.PATH
                        )
                    )
                }
                if (exported != null) {
                    svg = exported.svg
                    width = exported.width
                    height = exported.height
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 20_000) { svg != null }

        val exportedSvg = svg
        assertNotNull(exportedSvg)
        assertTrue(exportedSvg!!.contains("<path"))
        assertFalse(exportedSvg.contains("<text"))
        assertTrue(width > 0)
        assertTrue(height > 0)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        MathBlockRenderer.draw(
            Canvas(bitmap),
            MathBlock(
                id = ItemId("math-greek"),
                z = 0,
                x = 0f,
                y = 0f,
                width = width.toFloat(),
                height = height.toFloat(),
                latex = "Greek",
                svg = exportedSvg,
                svgWidth = width.toFloat(),
                svgHeight = height.toFloat(),
                createdAt = Instant.EPOCH
            ),
            scale = 1f
        )

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val inked = pixels.count { Color.alpha(it) > 0 }
        assertTrue("Expected visible Greek math glyphs, got $inked pixels", inked > 100)
    }
}
