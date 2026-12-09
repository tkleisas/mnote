package dev.mnote.app.ui.editor

internal class StrokeHistory(private val limit: Int = DEFAULT_LIMIT) {
    private val undoStack = ArrayDeque<StrokeEdit>()
    private val redoStack = ArrayDeque<StrokeEdit>()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun record(edit: StrokeEdit) {
        undoStack.addLast(edit)
        while (undoStack.size > limit) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun takeUndo(): StrokeEdit? = undoStack.removeLastOrNull()

    fun takeRedo(): StrokeEdit? = redoStack.removeLastOrNull()

    fun pushRedo(edit: StrokeEdit) {
        redoStack.addLast(edit)
    }

    fun pushUndo(edit: StrokeEdit) {
        undoStack.addLast(edit)
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }

    companion object {
        const val DEFAULT_LIMIT: Int = 50
    }
}
