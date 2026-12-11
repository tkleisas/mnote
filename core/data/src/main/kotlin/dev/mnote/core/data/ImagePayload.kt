package dev.mnote.core.data

import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.NewImageBlock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray

internal const val IMAGE_ITEM_KIND = "image"

private const val INLINE_VERSION = 1
private const val ASSET_VERSION = 2

@Serializable
private data class ImagePayload(
    val version: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float = 0f,
    val png: ByteArray? = null,
    val asset: String? = null
)

internal data class DecodedImage(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val png: ByteArray?,
    val asset: String?,
    val rotationDegrees: Float = 0f
) {
    fun toNewImageBlock(): NewImageBlock = NewImageBlock(
        x = x,
        y = y,
        width = width,
        height = height,
        png = requireNotNull(png) { "Inline image payload has no PNG bytes" },
        rotationDegrees = rotationDegrees
    )
}

@OptIn(ExperimentalSerializationApi::class)
internal object ImagePayloadCodec {
    private val cbor = Cbor {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(image: NewImageBlock, asset: String? = null): ByteArray = cbor.encodeToByteArray(
        ImagePayload(
            version = if (asset == null) INLINE_VERSION else ASSET_VERSION,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            rotationDegrees = image.rotationDegrees,
            png = if (asset == null) image.png else null,
            asset = asset
        )
    )

    fun encode(image: ImageBlock, asset: String? = null): ByteArray = cbor.encodeToByteArray(
        ImagePayload(
            version = if (asset == null) INLINE_VERSION else ASSET_VERSION,
            x = image.x,
            y = image.y,
            width = image.width,
            height = image.height,
            rotationDegrees = image.rotationDegrees,
            png = if (asset == null) image.png else null,
            asset = asset
        )
    )

    fun decode(payload: ByteArray): DecodedImage {
        val decoded = cbor.decodeFromByteArray<ImagePayload>(payload)
        require(decoded.version == INLINE_VERSION || decoded.version == ASSET_VERSION) {
            "Unsupported image payload version ${decoded.version}"
        }
        require(decoded.png != null || decoded.asset != null) {
            "Image payload has neither inline bytes nor an asset"
        }
        return DecodedImage(
            x = decoded.x,
            y = decoded.y,
            width = decoded.width,
            height = decoded.height,
            png = decoded.png,
            asset = decoded.asset,
            rotationDegrees = decoded.rotationDegrees
        )
    }
}
