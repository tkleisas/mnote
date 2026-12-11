package dev.mnote.app.ui.editor

import dev.mnote.core.model.InkStroke

internal sealed interface StrokeEdit {
    val strokes: List<InkStroke>

    data class Added(override val strokes: List<InkStroke>) : StrokeEdit

    data class Removed(override val strokes: List<InkStroke>) : StrokeEdit

    data class Transformed(val before: List<InkStroke>, val after: List<InkStroke>) : StrokeEdit {
        override val strokes: List<InkStroke>
            get() = after
    }
}
