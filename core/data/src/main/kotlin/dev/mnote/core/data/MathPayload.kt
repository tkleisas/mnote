package dev.mnote.core.data

import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewMathBlock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val MATH_ITEM_KIND = "math"

@Serializable
private data class MathPayload(
    val version: Int,
    val latex: String,
    val svg: String,
    val svgWidth: Float,
    val svgHeight: Float,
    val rotationDegrees: Float = 0f,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val sourceMathId: String? = null,
    val sourceRevision: String? = null,
    val kernelOperation: String? = null
)

internal data class DecodedMath(val block: NewMathBlock)

@OptIn(ExperimentalSerializationApi::class)
internal object MathPayloadCodec {
    private const val CURRENT_VERSION = 2
    private const val MIN_SUPPORTED_VERSION = 1
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(block: NewMathBlock): ByteArray = cbor.encodeToByteArray(
        MathPayload(
            version = CURRENT_VERSION,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            rotationDegrees = block.rotationDegrees,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            sourceMathId = block.sourceMathId?.value,
            sourceRevision = block.sourceRevision,
            kernelOperation = block.kernelOperation
        )
    )

    fun encode(block: MathBlock): ByteArray = cbor.encodeToByteArray(
        MathPayload(
            version = CURRENT_VERSION,
            latex = block.latex,
            svg = block.svg,
            svgWidth = block.svgWidth,
            svgHeight = block.svgHeight,
            rotationDegrees = block.rotationDegrees,
            x = block.x,
            y = block.y,
            width = block.width,
            height = block.height,
            sourceMathId = block.sourceMathId?.value,
            sourceRevision = block.sourceRevision,
            kernelOperation = block.kernelOperation
        )
    )

    fun decode(payload: ByteArray): DecodedMath {
        val decoded = cbor.decodeFromByteArray<MathPayload>(payload)
        require(decoded.version in MIN_SUPPORTED_VERSION..CURRENT_VERSION) {
            "Unsupported math payload version ${decoded.version}"
        }
        return DecodedMath(
            block = NewMathBlock(
                x = decoded.x,
                y = decoded.y,
                width = decoded.width,
                height = decoded.height,
                latex = decoded.latex,
                svg = decoded.svg,
                svgWidth = decoded.svgWidth,
                svgHeight = decoded.svgHeight,
                rotationDegrees = decoded.rotationDegrees,
                sourceMathId = decoded.sourceMathId?.let(::ItemId),
                sourceRevision = decoded.sourceRevision,
                kernelOperation = decoded.kernelOperation
            )
        )
    }
}
