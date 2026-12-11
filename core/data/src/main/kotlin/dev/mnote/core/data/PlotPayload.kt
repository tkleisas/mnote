package dev.mnote.core.data

import dev.mnote.core.model.DEFAULT_AXIS_COLOR
import dev.mnote.core.model.DEFAULT_GRID_COLOR
import dev.mnote.core.model.DEFAULT_SURFACE_COLOR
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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val PLOT_ITEM_KIND = "plot"

private const val CURRENT_VERSION = 1

@Serializable
private data class PlotPayload(
    val version: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float = 0f,
    val expressionLatex: String,
    val kind: String,
    val xMin: Double = 0.0,
    val xMax: Double = 1.0,
    val yMin: Double? = null,
    val yMax: Double? = null,
    val series: List<SeriesDto> = emptyList(),
    val xValues: List<Double> = emptyList(),
    val yValues: List<Double> = emptyList(),
    val zValues: List<List<Double?>> = emptyList(),
    val camera: CameraDto = CameraDto(),
    val surfaceStyle: SurfaceStyleDto = SurfaceStyleDto(),
    val style: StyleDto = StyleDto(),
    val sourceMathId: String? = null,
    val sourceRevision: String? = null
)

@Serializable
private data class SeriesDto(
    val label: String,
    val points: List<PointDto>,
    val colorArgb: Int,
    val widthPt: Float,
    val dash: String,
    val opacity: Float,
    val showMarkers: Boolean
)

@Serializable
private data class PointDto(val x: Double, val y: Double)

@Serializable
private data class CameraDto(
    val yawDegrees: Float = 35f,
    val pitchDegrees: Float = 25f,
    val zoom: Float = 1f,
    val orthographic: Boolean = true
)

@Serializable
private data class SurfaceStyleDto(
    val colorArgb: Int = DEFAULT_SURFACE_COLOR,
    val opacity: Float = 0.85f,
    val wireframe: Boolean = false,
    val showAxes: Boolean = true
)

@Serializable
private data class StyleDto(
    val backgroundColorArgb: Int? = null,
    val axisColorArgb: Int = DEFAULT_AXIS_COLOR,
    val gridColorArgb: Int = DEFAULT_GRID_COLOR,
    val showAxes: Boolean = true,
    val showGrid: Boolean = true,
    val title: String? = null,
    val xLabel: String = "x",
    val yLabel: String = "y",
    val zLabel: String = "z"
)

internal data class DecodedPlot(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float,
    val spec: PlotSpec,
    val style: PlotStyle,
    val sourceMathId: ItemId?,
    val sourceRevision: String?
) {
    fun toNewPlotBlock(): NewPlotBlock = NewPlotBlock(
        x = x,
        y = y,
        width = width,
        height = height,
        spec = spec,
        style = style,
        sourceMathId = sourceMathId,
        sourceRevision = sourceRevision
    )
}

@OptIn(ExperimentalSerializationApi::class)
internal object PlotPayloadCodec {
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(plot: NewPlotBlock): ByteArray = encode(
        x = plot.x,
        y = plot.y,
        width = plot.width,
        height = plot.height,
        rotationDegrees = 0f,
        spec = plot.spec,
        style = plot.style,
        sourceMathId = plot.sourceMathId,
        sourceRevision = plot.sourceRevision
    )

    fun encode(plot: PlotBlock): ByteArray = encode(
        x = plot.x,
        y = plot.y,
        width = plot.width,
        height = plot.height,
        rotationDegrees = plot.rotationDegrees,
        spec = plot.spec,
        style = plot.style,
        sourceMathId = plot.sourceMathId,
        sourceRevision = plot.sourceRevision
    )

    @Suppress("LongMethod", "LongParameterList")
    private fun encode(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float,
        spec: PlotSpec,
        style: PlotStyle,
        sourceMathId: ItemId?,
        sourceRevision: String?
    ): ByteArray {
        val payload = when (spec) {
            is PlotSpec.Curve2D -> PlotPayload(
                version = CURRENT_VERSION,
                x = x,
                y = y,
                width = width,
                height = height,
                rotationDegrees = rotationDegrees,
                expressionLatex = spec.expressionLatex,
                kind = KIND_CURVE_2D,
                xMin = spec.xMin,
                xMax = spec.xMax,
                yMin = spec.yMin,
                yMax = spec.yMax,
                series = spec.series.map { series ->
                    SeriesDto(
                        label = series.label,
                        points = series.points.map { PointDto(it.x, it.y) },
                        colorArgb = series.style.colorArgb,
                        widthPt = series.style.widthPt,
                        dash = series.style.dash.name,
                        opacity = series.style.opacity,
                        showMarkers = series.style.showMarkers
                    )
                },
                style = style.toDto(),
                sourceMathId = sourceMathId?.value,
                sourceRevision = sourceRevision
            )

            is PlotSpec.Surface3D -> PlotPayload(
                version = CURRENT_VERSION,
                x = x,
                y = y,
                width = width,
                height = height,
                rotationDegrees = rotationDegrees,
                expressionLatex = spec.expressionLatex,
                kind = KIND_SURFACE_3D,
                xValues = spec.xValues,
                yValues = spec.yValues,
                zValues = spec.zValues,
                camera = CameraDto(
                    yawDegrees = spec.camera.yawDegrees,
                    pitchDegrees = spec.camera.pitchDegrees,
                    zoom = spec.camera.zoom,
                    orthographic = spec.camera.orthographic
                ),
                surfaceStyle = SurfaceStyleDto(
                    colorArgb = spec.surfaceStyle.colorArgb,
                    opacity = spec.surfaceStyle.opacity,
                    wireframe = spec.surfaceStyle.wireframe,
                    showAxes = spec.surfaceStyle.showAxes
                ),
                style = style.toDto(),
                sourceMathId = sourceMathId?.value,
                sourceRevision = sourceRevision
            )
        }
        return cbor.encodeToByteArray(payload)
    }

    @Suppress("LongMethod")
    fun decode(payload: ByteArray): DecodedPlot {
        val decoded = cbor.decodeFromByteArray<PlotPayload>(payload)
        require(decoded.version == CURRENT_VERSION) {
            "Unsupported plot payload version ${decoded.version}"
        }
        val spec = when (decoded.kind) {
            KIND_CURVE_2D -> PlotSpec.Curve2D(
                expressionLatex = decoded.expressionLatex,
                xMin = decoded.xMin,
                xMax = decoded.xMax,
                yMin = decoded.yMin,
                yMax = decoded.yMax,
                series = decoded.series.map { series ->
                    PlotCurve2D(
                        label = series.label,
                        points = series.points.map { PlotPoint2D(it.x, it.y) },
                        style = PlotSeriesStyle(
                            colorArgb = series.colorArgb,
                            widthPt = series.widthPt,
                            dash = PlotDash.valueOf(series.dash),
                            opacity = series.opacity,
                            showMarkers = series.showMarkers
                        )
                    )
                }
            )

            KIND_SURFACE_3D -> PlotSpec.Surface3D(
                expressionLatex = decoded.expressionLatex,
                xValues = decoded.xValues,
                yValues = decoded.yValues,
                zValues = decoded.zValues,
                camera = PlotCamera3D(
                    yawDegrees = decoded.camera.yawDegrees,
                    pitchDegrees = decoded.camera.pitchDegrees,
                    zoom = decoded.camera.zoom,
                    orthographic = decoded.camera.orthographic
                ),
                surfaceStyle = PlotSurfaceStyle(
                    colorArgb = decoded.surfaceStyle.colorArgb,
                    opacity = decoded.surfaceStyle.opacity,
                    wireframe = decoded.surfaceStyle.wireframe,
                    showAxes = decoded.surfaceStyle.showAxes
                )
            )

            else -> error("Unsupported plot kind ${decoded.kind}")
        }
        return DecodedPlot(
            x = decoded.x,
            y = decoded.y,
            width = decoded.width,
            height = decoded.height,
            rotationDegrees = decoded.rotationDegrees,
            spec = spec,
            style = PlotStyle(
                backgroundColorArgb = decoded.style.backgroundColorArgb,
                axisColorArgb = decoded.style.axisColorArgb,
                gridColorArgb = decoded.style.gridColorArgb,
                showAxes = decoded.style.showAxes,
                showGrid = decoded.style.showGrid,
                title = decoded.style.title,
                xLabel = decoded.style.xLabel,
                yLabel = decoded.style.yLabel,
                zLabel = decoded.style.zLabel
            ),
            sourceMathId = decoded.sourceMathId?.let(::ItemId),
            sourceRevision = decoded.sourceRevision
        )
    }

    private fun PlotStyle.toDto() = StyleDto(
        backgroundColorArgb = backgroundColorArgb,
        axisColorArgb = axisColorArgb,
        gridColorArgb = gridColorArgb,
        showAxes = showAxes,
        showGrid = showGrid,
        title = title,
        xLabel = xLabel,
        yLabel = yLabel,
        zLabel = zLabel
    )

    private const val KIND_CURVE_2D = "curve2d"
    private const val KIND_SURFACE_3D = "surface3d"
}
