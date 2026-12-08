package dev.mnote.app.ui.format

import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DateFormatsTest {
    @Test
    fun `dates follow the active locale`() {
        val instant = Instant.parse("2026-12-08T12:00:00Z")

        val english = formatUpdatedAt(instant, Locale.ENGLISH, ZoneOffset.UTC)
        val greek = formatUpdatedAt(instant, Locale.forLanguageTag("el"), ZoneOffset.UTC)

        assertNotEquals(english, greek)
        assertTrue(english.contains("2026"))
        assertTrue(greek.contains("2026"))
    }
}
