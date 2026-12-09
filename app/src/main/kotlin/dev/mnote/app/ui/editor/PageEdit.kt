package dev.mnote.app.ui.editor

import dev.mnote.core.model.GeometryShape

internal sealed interface PageEdit {
    data class Ink(val edit: StrokeEdit) : PageEdit

    data class ShapeAdded(val shape: GeometryShape) : PageEdit

    data class ShapeRemoved(val shape: GeometryShape) : PageEdit

    data class ShapeUpdated(val before: GeometryShape, val after: GeometryShape) : PageEdit

    data class Composite(val edits: List<PageEdit>) : PageEdit {
        init {
            require(edits.isNotEmpty()) { "A composite edit needs at least one child" }
        }
    }
}
