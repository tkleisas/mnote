package dev.mnote.core.model

enum class PageFormat(val portraitWidthPt: Float, val portraitHeightPt: Float) {
    A4(portraitWidthPt = 595f, portraitHeightPt = 842f),
    SLIDE_16_10(portraitWidthPt = 800f, portraitHeightPt = 1_280f),
    SLIDE_16_9(portraitWidthPt = 720f, portraitHeightPt = 1_280f)
}

enum class PageOrientation {
    PORTRAIT,
    LANDSCAPE
}

/**
 * Default page geometry for a new notebook. Existing notebooks keep their
 * physical page setup; changing this setting does not rewrite existing pages.
 */
data class PageSetup(
    val format: PageFormat = PageFormat.A4,
    val orientation: PageOrientation = PageOrientation.PORTRAIT
) {
    val spec: PageSpec
        get() = when (orientation) {
            PageOrientation.PORTRAIT -> PageSpec(
                widthPt = format.portraitWidthPt,
                heightPt = format.portraitHeightPt
            )

            PageOrientation.LANDSCAPE -> PageSpec(
                widthPt = format.portraitHeightPt,
                heightPt = format.portraitWidthPt
            )
        }
}
