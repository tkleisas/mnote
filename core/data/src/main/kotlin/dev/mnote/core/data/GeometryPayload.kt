package dev.mnote.core.data

import dev.mnote.core.model.GeometryKind
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.GeometryStyle
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.ShapePoint
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val GEOMETRY_ITEM_KIND = "shape"

@Serializable
private data class PointPayload(val x: Float, val y: Float)

@Serializable
private data class GeometryPayload(
    val version: Int,
    val kind: String,
    val points: List<PointPayload>,
    val strokeColorArgb: Int,
    val strokeWidthPt: Float,
    val fillColorArgb: Int? = null,
    val text: String? = null,
    val rotationDegrees: Float = 0f
)

internal data class DecodedGeometry(val shape: NewGeometryShape)

@OptIn(ExperimentalSerializationApi::class)
internal object GeometryPayloadCodec {
    private const val CURRENT_VERSION = 1
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(shape: NewGeometryShape): ByteArray = cbor.encodeToByteArray(
        GeometryPayload(
            version = CURRENT_VERSION,
            kind = shape.kind.name,
            points = shape.points.map { PointPayload(it.x, it.y) },
            strokeColorArgb = shape.style.strokeColorArgb,
            strokeWidthPt = shape.style.strokeWidthPt,
            fillColorArgb = shape.style.fillColorArgb,
            text = shape.text,
            rotationDegrees = shape.rotationDegrees
        )
    )

    fun encode(shape: GeometryShape): ByteArray = cbor.encodeToByteArray(
        GeometryPayload(
            version = CURRENT_VERSION,
            kind = shape.kind.name,
            points = shape.points.map { PointPayload(it.x, it.y) },
            strokeColorArgb = shape.style.strokeColorArgb,
            strokeWidthPt = shape.style.strokeWidthPt,
            fillColorArgb = shape.style.fillColorArgb,
            text = shape.text,
            rotationDegrees = shape.rotationDegrees
        )
    )

    fun decode(payload: ByteArray): DecodedGeometry {
        val decoded = cbor.decodeFromByteArray<GeometryPayload>(payload)
        require(decoded.version == CURRENT_VERSION) {
            "Unsupported geometry payload version ${decoded.version}"
        }
        return DecodedGeometry(
            shape = NewGeometryShape(
                kind = GeometryKind.valueOf(decoded.kind),
                points = decoded.points.map { ShapePoint(it.x, it.y) },
                style = GeometryStyle(
                    strokeColorArgb = decoded.strokeColorArgb,
                    strokeWidthPt = decoded.strokeWidthPt,
                    fillColorArgb = decoded.fillColorArgb
                ),
                text = decoded.text,
                rotationDegrees = decoded.rotationDegrees
            )
        )
    }
}
