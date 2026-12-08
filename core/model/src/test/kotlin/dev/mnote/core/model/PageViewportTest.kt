package dev.mnote.core.model

import io.kotest.assertions.throwables.shouldThrow
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class PageViewportTest {
    @Test
    fun `A4 is centred and fitted to the smaller dimension`() {
        val viewport = PageViewport.fit(
            spec = PageSpec.A4_PORTRAIT,
            containerWidthPx = 1_000f,
            containerHeightPx = 1_000f
        )

        assertEquals(1_000f / 842f, viewport.scale, 0.0001f)
        assertEquals(146.674f, viewport.offsetX, 0.01f)
        assertEquals(0f, viewport.offsetY, 0.01f)

        val topLeft = viewport.pageToScreen(Point(0f, 0f))
        assertEquals(viewport.offsetX, topLeft.x, 0.01f)
        assertEquals(0f, topLeft.y, 0.01f)

        val bottomRight = viewport.pageToScreen(Point(595f, 842f))
        assertEquals(853.326f, bottomRight.x, 0.01f)
        assertEquals(1_000f, bottomRight.y, 0.01f)
    }

    @Test
    fun `screen to page round-trips`() {
        val viewport = PageViewport.fit(PageSpec.A4_PORTRAIT, 800f, 1_200f)
        val pagePoint = Point(123.5f, 678.25f)

        val roundTripped = viewport.screenToPage(viewport.pageToScreen(pagePoint))

        assertEquals(pagePoint.x, roundTripped.x, 0.001f)
        assertEquals(pagePoint.y, roundTripped.y, 0.001f)
    }

    @Test
    fun `wide slide fills width and is centred vertically`() {
        val viewport = PageViewport.fit(PageSpec.SLIDE_16_9, 1_200f, 800f)

        assertEquals(0.9375f, viewport.scale, 0.0001f)
        assertEquals(0f, viewport.offsetX, 0.01f)
        assertEquals(62.5f, viewport.offsetY, 0.01f)
    }

    @Test
    fun `padding reduces the available area`() {
        val viewport = PageViewport.fit(
            spec = PageSpec.A4_PORTRAIT,
            containerWidthPx = 1_000f,
            containerHeightPx = 1_000f,
            paddingPx = 50f
        )

        assertEquals(900f / 842f, viewport.scale, 0.0001f)
        assertEquals(182.0f, viewport.offsetX, 0.2f)
        assertEquals(50f, viewport.offsetY, 0.01f)
    }

    @Test
    fun `invalid containers are rejected`() {
        shouldThrow<IllegalArgumentException> {
            PageViewport.fit(PageSpec.A4_PORTRAIT, containerWidthPx = 0f, containerHeightPx = 100f)
        }
        shouldThrow<IllegalArgumentException> {
            PageViewport.fit(PageSpec.A4_PORTRAIT, 100f, 100f, paddingPx = -1f)
        }
    }
}
