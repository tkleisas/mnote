package dev.mnote.app.recognition

import kotlin.test.assertEquals
import org.junit.Test

class ByteLevelTokenizerTest {
    private val tokenizer = ByteLevelTokenizer(
        listOf("<pad>", "<s>", "</s>", "<unk>", "<mask>", "Ġ", "h", "i", "Î", "±")
    )

    @Test
    fun `decodes byte-level spaces and ascii`() {
        assertEquals("hi", tokenizer.decode(listOf(5, 6, 7)))
    }

    @Test
    fun `skips special tokens`() {
        assertEquals("hi", tokenizer.decode(listOf(0, 6, 1, 7, 2)))
    }

    @Test
    fun `decodes multi-byte utf8`() {
        assertEquals("α", tokenizer.decode(listOf(8, 9)))
    }
}
