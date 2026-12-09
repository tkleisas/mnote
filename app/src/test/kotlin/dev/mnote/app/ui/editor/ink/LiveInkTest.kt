package dev.mnote.app.ui.editor.ink

import kotlin.test.assertEquals
import org.junit.Test

class LiveInkTest {
    @Test
    fun `ink colour is encoded as rgb hex`() {
        assertEquals("#c62828", inkColorHex(0xFFC62828.toInt()))
        assertEquals("#1a1a1a", inkColorHex(0xFF1A1A1A.toInt()))
    }

    @Test
    fun `alpha is discarded from the wire colour`() {
        assertEquals("#1565c0", inkColorHex(0x801565C0.toInt()))
    }
}
