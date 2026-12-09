package dev.mnote.app.ui.editor.math

import android.content.res.Configuration

internal enum class MathEditorSplit {
    SIDE_BY_SIDE,
    STACKED
}

/**
 * Orientation policy for the half-screen math editor.
 *
 * Landscape keeps the preview visible beside the editor. Portrait stacks the
 * preview above it, and the preview collapses to a strip while the IME is open.
 */
internal fun mathEditorSplit(orientation: Int): MathEditorSplit =
    if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
        MathEditorSplit.SIDE_BY_SIDE
    } else {
        MathEditorSplit.STACKED
    }

internal fun shouldCompactPreview(split: MathEditorSplit, keyboardVisible: Boolean): Boolean =
    split == MathEditorSplit.STACKED && keyboardVisible
