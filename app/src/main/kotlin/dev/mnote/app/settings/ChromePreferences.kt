package dev.mnote.app.settings

enum class PaletteMode {
    EDGE_SNAP,
    FLOATING,
    DOCKED
}

enum class PaletteSide {
    LEFT,
    RIGHT
}

enum class NotebookChipMode {
    EXPANDED,
    COMPACT
}

data class ChromePreferences(
    val paletteMode: PaletteMode = PaletteMode.EDGE_SNAP,
    val paletteSide: PaletteSide = PaletteSide.RIGHT,
    val notebookChipMode: NotebookChipMode = NotebookChipMode.COMPACT,
    val hideSystemBars: Boolean = true,
    val paletteX: Float = 0.94f,
    val paletteY: Float = 0.35f,
    val edgeY: Float = 0.35f
) {
    companion object {
        const val DEFAULT_PALETTE_X = 0.94f
        const val DEFAULT_PALETTE_Y = 0.35f
        const val DEFAULT_EDGE_Y = 0.35f
    }
}
