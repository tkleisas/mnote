package dev.mnote.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfExportNamingTest {
    @Test
    fun `pdf names sanitize path separators and reserved characters`() {
        assertEquals("A_B_C_.pdf", suggestedPdfName("A/B:C*"))
    }

    @Test
    fun `blank titles fall back to the app name`() {
        assertEquals("mnote.pdf", suggestedPdfName("   "))
    }
}
