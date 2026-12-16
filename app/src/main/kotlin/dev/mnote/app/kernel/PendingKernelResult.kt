package dev.mnote.app.kernel

import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.Page

data class PendingKernelResult(
    val id: Long,
    val pageId: dev.mnote.core.model.PageId,
    val sourceMathId: ItemId,
    val sourceRevision: String,
    val operation: KernelOperation,
    val latex: String,
    val targetResultId: ItemId? = null
)

@Suppress("ReturnCount")
fun MathBlock.isStaleKernelResult(page: Page): Boolean {
    val sourceId = sourceMathId ?: return false
    val source = page.mathBlocks.firstOrNull { it.id == sourceId } ?: return true
    return source.latex != sourceRevision
}

fun Page.staleMathResultIds(): Set<ItemId> = mathBlocks.filter { it.isStaleKernelResult(this) }.map { it.id }.toSet()

fun detectKernelVariable(latex: String): String {
    val stripped = latex.replace(COMMAND_PATTERN, " ")
    val letters = stripped.filter { it in ASCII_LETTERS }.map { it.toString() }.toSet()
    return PREFERRED_VARIABLES.firstOrNull { it in letters } ?: "x"
}

fun kernelOperationFromName(name: String?): KernelOperation? =
    name?.let { stored -> KernelOperation.entries.firstOrNull { it.name == stored } }

private val COMMAND_PATTERN = Regex("\\\\[A-Za-z]+")
private const val ASCII_LETTERS = "abcdefghijklmnopqrstuvwxyz"
private val PREFERRED_VARIABLES = listOf("x", "y", "z", "t", "n", "a", "b", "c", "u", "v", "w")
