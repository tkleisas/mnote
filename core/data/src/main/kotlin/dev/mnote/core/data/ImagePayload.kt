package dev.mnote.core.data

import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.NewImageBlock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val IMAGE_ITEM_KIND = "image"

@Serializable
private data class ImagePayload(
    val version: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val png: ByteArray
)

internal data class DecodedImage(val image: NewImageBlock)

@OptIn(ExperimentalSerializationApi::class)
internal object ImagePayloadCodec {
    private const val CURRENT_VERSION = 1
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(image: NewImageBlock): ByteArray = cbor.encodeToByteArray(
        ImagePayload(
            version = CURRENT_VERSION,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            png = image.png
        )
    )

    fun encode(image: ImageBlock): ByteArray = cbor.encodeToByteArray(
        ImagePayload(
            version = CURRENT_VERSION,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            png = image.png
        )
    )

    fun decode(payload: ByteArray): DecodedImage {
        val decoded = cbor.decodeFromByteArray<ImagePayload>(payload)
        require(decoded.version == CURRENT_VERSION) {
            "Unsupported image payload version ${decoded.version}"
        }
        return DecodedImage(
            image = NewImageBlock(
                x = decoded.x,
                y = decoded.y,
                width = decoded.width,
                height = decoded.height,
                png = decoded.png
            )
        )
    }
}
