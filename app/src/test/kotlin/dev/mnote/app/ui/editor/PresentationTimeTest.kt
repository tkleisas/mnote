package dev.mnote.app.ui.editor

import kotlin.test.assertEquals
import org.junit.Test

class PresentationTimeTest {
    @Test
    fun `formats minutes and seconds`() {
        assertEquals("00:00", formatElapsedSeconds(0))
        assertEquals("01:05", formatElapsedSeconds(65))
    }

    @Test
    fun `formats hours`() {
        assertEquals("1:01:01", formatElapsedSeconds(3_661))
    }
}
