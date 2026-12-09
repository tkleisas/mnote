package dev.mnote.app.archive

import kotlin.test.assertFailsWith
import org.junit.Test

class PdfImportBudgetTest {
    @Test
    fun `budget accepts pages within both limits`() {
        val budget = PdfImportBudget(maxPixels = 100, maxPngBytes = 1_000)

        budget.record(pixels = 60, pngBytes = 500)
        budget.record(pixels = 40, pngBytes = 500)
    }

    @Test
    fun `budget rejects the page that exceeds the pixel limit`() {
        val budget = PdfImportBudget(maxPixels = 100, maxPngBytes = 1_000)

        budget.record(pixels = 90, pngBytes = 10)

        assertFailsWith<IllegalArgumentException> {
            budget.record(pixels = 11, pngBytes = 10)
        }
    }

    @Test
    fun `budget rejects the page that exceeds the PNG limit`() {
        val budget = PdfImportBudget(maxPixels = 1_000, maxPngBytes = 100)

        budget.record(pixels = 10, pngBytes = 90)

        assertFailsWith<IllegalArgumentException> {
            budget.record(pixels = 10, pngBytes = 11)
        }
    }
}
