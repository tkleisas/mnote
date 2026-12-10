package dev.mnote.core.data

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Stores PNG payloads outside SQLite keyed by their SHA-256 hash.
 *
 * The interface is deliberately small so tests can use an in-memory store and
 * the app can use files without making `core:data` depend on Android.
 */
interface ImageAssetStore {
    fun relativePath(sha256: String): String

    fun read(sha256: String): ByteArray?

    fun write(sha256: String, bytes: ByteArray)

    fun delete(sha256: String)

    fun list(): List<String>
}

class FileImageAssetStore(private val root: File) : ImageAssetStore {
    override fun relativePath(sha256: String): String = "assets/${sha256.take(2)}/$sha256.png"

    override fun read(sha256: String): ByteArray? = file(sha256).takeIf { it.isFile }?.readBytes()

    override fun write(sha256: String, bytes: ByteArray) {
        val target = file(sha256)
        if (target.isFile && target.length() == bytes.size.toLong()) return
        val parent = target.parentFile
            ?: throw IOException("Image asset path has no parent: ${target.path}")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException("Could not create image asset directory: ${parent.path}")
        }
        val temporary = File(parent, "$sha256.part")
        temporary.writeBytes(bytes)
        if (target.exists() && !target.delete()) {
            temporary.delete()
            throw IOException("Could not replace image asset: ${target.path}")
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IOException("Could not store image asset: ${target.path}")
        }
    }

    override fun delete(sha256: String) {
        file(sha256).delete()
    }

    override fun list(): List<String> = root.walkTopDown()
        .filter { it.isFile && it.extension == "png" }
        .map { it.nameWithoutExtension }
        .toList()

    private fun file(sha256: String): File = File(root, relativePath(sha256))
}

class InMemoryImageAssetStore : ImageAssetStore {
    private val assets = ConcurrentHashMap<String, ByteArray>()

    val size: Int
        get() = assets.size

    fun contains(sha256: String): Boolean = assets.containsKey(sha256)

    override fun relativePath(sha256: String): String = "assets/${sha256.take(2)}/$sha256.png"

    override fun read(sha256: String): ByteArray? = assets[sha256]?.copyOf()

    override fun write(sha256: String, bytes: ByteArray) {
        assets[sha256] = bytes.copyOf()
    }

    override fun delete(sha256: String) {
        assets.remove(sha256)
    }

    override fun list(): List<String> = assets.keys.toList()
}

private const val HEX_DIGITS_PER_BYTE = 2
private const val HEX_DIGIT_BITS = 4
private const val LOW_NIBBLE_MASK = 0x0F
private const val BYTE_MASK = 0xFF

internal fun sha256(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val hex = CharArray(digest.size * HEX_DIGITS_PER_BYTE)
    val digits = "0123456789abcdef"
    digest.forEachIndexed { index, byte ->
        val value = byte.toInt() and BYTE_MASK
        hex[index * HEX_DIGITS_PER_BYTE] = digits[value ushr HEX_DIGIT_BITS]
        hex[index * HEX_DIGITS_PER_BYTE + 1] = digits[value and LOW_NIBBLE_MASK]
    }
    return String(hex)
}
