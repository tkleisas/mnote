package dev.mnote.app.presentation

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class PresentationQrCodeTest {
    @Test
    fun `qr encoding returns a square matrix`() {
        val matrix = PresentationQrCode.encode("http://192.168.1.77:8080/s/token/", 256)

        assertEquals(256, matrix.width)
        assertEquals(256, matrix.height)
        assertTrue(hasDarkModule(matrix.width, matrix.height) { x, y -> matrix[x, y] })
    }

    private fun hasDarkModule(width: Int, height: Int, isDark: (Int, Int) -> Boolean): Boolean =
        (0 until width).any { x ->
            (0 until height).any { y -> isDark(x, y) }
        }
}
