package dev.mnote.core.model

/**
 * A complete notebook snapshot used by the `.mnote` backup format. Source IDs
 * are retained so a snapshot round-trips exactly; importers may assign new IDs
 * when restoring into a database.
 */
data class NotebookArchive(val notebook: Notebook, val pages: List<Page>) {
    init {
        require(pages.isNotEmpty()) { "A notebook archive must contain at least one page" }
        require(pages.all { it.notebookId == notebook.id }) {
            "Every archived page must belong to the archived notebook"
        }
    }
}
