package dev.mnote.app.ui.editor

internal class PageHistory(private val limit: Int = DEFAULT_LIMIT) {
    private val undoStack = ArrayDeque<PageEdit>()
    private val redoStack = ArrayDeque<PageEdit>()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun record(edit: PageEdit) {
        undoStack.addLast(edit)
        while (undoStack.size > limit) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun takeUndo(): PageEdit? = undoStack.removeLastOrNull()

    fun takeRedo(): PageEdit? = redoStack.removeLastOrNull()

    fun pushRedo(edit: PageEdit) {
        redoStack.addLast(edit)
    }

    fun pushUndo(edit: PageEdit) {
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
