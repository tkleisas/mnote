package dev.mnote.core.model

import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class PageSetupTest {
    @Test
    fun `A4 portrait is the default setup`() {
        val setup = PageSetup()

        assertEquals(PageFormat.A4, setup.format)
        assertEquals(PageOrientation.PORTRAIT, setup.orientation)
        assertEquals(PageSpec.A4_PORTRAIT, setup.spec)
    }

    @Test
    fun `landscape swaps the portrait dimensions for every format`() {
        assertEquals(PageSpec.A4_LANDSCAPE, PageSetup(PageFormat.A4, PageOrientation.LANDSCAPE).spec)
        assertEquals(
            PageSpec(widthPt = 1_280f, heightPt = 800f),
            PageSetup(PageFormat.SLIDE_16_10, PageOrientation.LANDSCAPE).spec
        )
        assertEquals(
            PageSpec(widthPt = 1_280f, heightPt = 720f),
            PageSetup(PageFormat.SLIDE_16_9, PageOrientation.LANDSCAPE).spec
        )
    }

    @Test
    fun `portrait slide formats preserve their aspect ratios`() {
        val slide16x10 = PageSetup(PageFormat.SLIDE_16_10).spec
        val slide16x9 = PageSetup(PageFormat.SLIDE_16_9).spec

        assertEquals(16f / 10f, slide16x10.heightPt / slide16x10.widthPt, 0.001f)
        assertEquals(16f / 9f, slide16x9.heightPt / slide16x9.widthPt, 0.001f)
    }
}
