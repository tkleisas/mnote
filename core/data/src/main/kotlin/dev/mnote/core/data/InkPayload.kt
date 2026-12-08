package dev.mnote.core.data

import dev.mnote.core.model.BrushFamilyId
import dev.mnote.core.model.BrushSpec
import dev.mnote.core.model.NewInkStroke
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val INK_ITEM_KIND = "ink"

@Serializable
private data class InkPayload(
    val version: Int,
    val input: ByteArray,
    val colorArgb: Int,
    val sizePt: Float,
    val epsilon: Float,
    val family: String
)

internal data class DecodedInk(val input: ByteArray, val brush: BrushSpec)

@OptIn(ExperimentalSerializationApi::class)
internal object InkPayloadCodec {
    private const val CURRENT_VERSION = 1
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(stroke: NewInkStroke): ByteArray = cbor.encodeToByteArray(
        InkPayload(
            version = CURRENT_VERSION,
            input = stroke.input,
            colorArgb = stroke.brush.colorArgb,
            sizePt = stroke.brush.sizePt,
            epsilon = stroke.brush.epsilon,
            family = stroke.brush.family.name
        )
    )

    fun decode(payload: ByteArray): DecodedInk {
        val decoded = cbor.decodeFromByteArray<InkPayload>(payload)
        require(decoded.version == CURRENT_VERSION) {
            "Unsupported ink payload version ${decoded.version}"
        }
        return DecodedInk(
            input = decoded.input,
            brush = BrushSpec(
                colorArgb = decoded.colorArgb,
                sizePt = decoded.sizePt,
                epsilon = decoded.epsilon,
                family = BrushFamilyId.valueOf(decoded.family)
            )
        )
    }
}
