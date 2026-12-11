package dev.mnote.core.data

import dev.mnote.core.model.DEFAULT_PLOT_COLOR
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCamera3D
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotDash
import dev.mnote.core.model.PlotPoint2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.PlotSurfaceStyle
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.jupiter.api.Test

class PlotPayloadTest {
    @Test
    fun `curve plot payload round-trips style and points`() {
        val plot = NewPlotBlock(
            x = 10f,
            y = 20f,
            width = 200f,
            height = 120f,
            spec = PlotSpec.Curve2D(
                expressionLatex = "\\sin(x)",
                xMin = 0.0,
                xMax = 6.28,
                series = listOf(
                    PlotCurve2D(
                        label = "sin",
                        points = listOf(PlotPoint2D(0.0, 0.0), PlotPoint2D(1.0, 0.84)),
                        style = PlotSeriesStyle(
                            colorArgb = DEFAULT_PLOT_COLOR,
                            widthPt = 2f,
                            dash = PlotDash.DASHED,
                            opacity = 0.8f,
                            showMarkers = true
                        )
                    )
                )
            ),
            style = PlotStyle(title = "Sine", xLabel = "t")
        )

        val decoded = PlotPayloadCodec.decode(PlotPayloadCodec.encode(plot))
        val spec = assertIs<PlotSpec.Curve2D>(decoded.spec)

        assertEquals(plot.x, decoded.x)
        assertEquals("Sine", decoded.style.title)
        assertEquals("t", decoded.style.xLabel)
        assertEquals(1, spec.series.size)
        assertEquals("sin", spec.series.single().label)
        assertEquals(PlotDash.DASHED, spec.series.single().style.dash)
        assertEquals(0.84, spec.series.single().points.last().y)
    }

    @Test
    fun `stored surface plot payload preserves camera and grid`() {
        val plot = PlotBlock(
            id = ItemId("plot-1"),
            z = 3,
            x = 10f,
            y = 20f,
            width = 200f,
            height = 150f,
            spec = PlotSpec.Surface3D(
                expressionLatex = "x^2+y^2",
                xValues = listOf(-1.0, 0.0, 1.0),
                yValues = listOf(-1.0, 1.0),
                zValues = listOf(listOf(2.0, 1.0, 2.0), listOf(2.0, 1.0, 2.0)),
                camera = PlotCamera3D(yawDegrees = 50f, pitchDegrees = 30f, zoom = 1.5f),
                surfaceStyle = PlotSurfaceStyle(
                    opacity = 0.5f,
                    wireframe = true,
                    showAxes = false
                )
            ),
            style = PlotStyle(showGrid = false),
            createdAt = Instant.EPOCH,
            rotationDegrees = 15f
        )

        val decoded = PlotPayloadCodec.decode(PlotPayloadCodec.encode(plot))
        val spec = assertIs<PlotSpec.Surface3D>(decoded.spec)

        assertEquals(15f, decoded.rotationDegrees)
        assertEquals(50f, spec.camera.yawDegrees)
        assertEquals(1.5f, spec.camera.zoom)
        assertEquals(0.5f, spec.surfaceStyle.opacity)
        assertEquals(true, spec.surfaceStyle.wireframe)
        assertEquals(false, decoded.style.showGrid)
    }
}
