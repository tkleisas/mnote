package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class PageSpecTest {
    @Test
    fun `A4 portrait uses the standard point dimensions`() {
        assertEquals(595f, PageSpec.A4_PORTRAIT.widthPt)
        assertEquals(842f, PageSpec.A4_PORTRAIT.heightPt)
    }

    @Test
    fun `A4 landscape swaps the dimensions`() {
        assertEquals(PageSpec.A4_PORTRAIT.widthPt, PageSpec.A4_LANDSCAPE.heightPt)
        assertEquals(PageSpec.A4_PORTRAIT.heightPt, PageSpec.A4_LANDSCAPE.widthPt)
    }

    @Test
    fun `slide sizes keep their intended aspect ratios`() {
        assertEquals(16f / 10f, PageSpec.SLIDE_16_10.aspectRatio, 0.0001f)
        assertEquals(16f / 9f, PageSpec.SLIDE_16_9.aspectRatio, 0.0001f)
    }

    @Test
    fun `non-positive dimensions are rejected`() {
        shouldThrow<IllegalArgumentException> { PageSpec(widthPt = 0f, heightPt = 842f) }
        shouldThrow<IllegalArgumentException> { PageSpec(widthPt = 595f, heightPt = -1f) }
    }
}
