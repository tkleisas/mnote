@file:Suppress("MagicNumber")

package dev.mnote.app.recognition

import android.content.Context
import java.io.IOException

/**
 * Decodes the byte-level BPE vocabulary used by Pix2Text-MFR.
 *
 * The model only needs decoding at inference time. The 1,200-token vocabulary
 * is shipped as one token per line, with the same ids as `tokenizer.json`.
 * Special tokens 0-4 are omitted from the output.
 */
internal class ByteLevelTokenizer(private val tokens: List<String>) {
    private val unicodeToByte: Map<Char, Int> = buildByteDecoder()

    fun decode(ids: List<Int>): String {
        val encoded = StringBuilder()
        ids.forEach { id ->
            if (id <= SPECIAL_TOKEN_MAX) return@forEach
            tokens.getOrNull(id)?.let(encoded::append)
        }
        val bytes = ByteArray(encoded.length)
        encoded.forEachIndexed { index, char ->
            bytes[index] = (unicodeToByte[char] ?: char.code).toByte()
        }
        return bytes.toString(Charsets.UTF_8).trim()
    }

    companion object {
        private const val SPECIAL_TOKEN_MAX = 4

        fun fromAssets(context: Context): ByteLevelTokenizer {
            val tokens = context.assets.open(Pix2TextModel.TOKENS_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { reader -> reader.readLines() }
            if (tokens.isEmpty()) {
                throw IOException("The recognition tokenizer is empty")
            }
            return ByteLevelTokenizer(tokens)
        }

        private fun buildByteDecoder(): Map<Char, Int> {
            val bytes = mutableListOf<Int>()
            for (byte in '!'.code..'~'.code) bytes += byte
            for (byte in '¡'.code..'¬'.code) bytes += byte
            for (byte in '®'.code..'ÿ'.code) bytes += byte
            val codepoints = bytes.toMutableList()
            var extra = 0
            for (byte in 0..255) {
                if (byte !in bytes) {
                    bytes += byte
                    codepoints += 256 + extra
                    extra++
                }
            }
            return bytes.zip(codepoints.map { it.toChar() })
                .associate { (byte, char) -> char to byte }
        }
    }
}
