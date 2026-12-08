package dev.mnote.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary

@Composable
fun PageManagerDialog(
    pages: List<PageSummary>,
    currentPageId: PageId?,
    onSelect: (PageId) -> Unit,
    onMove: (PageId, Int) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pages_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                pages.forEachIndexed { index, page ->
                    PageRow(
                        index = index,
                        pageCount = pages.size,
                        isCurrent = page.id == currentPageId,
                        onSelect = { onSelect(page.id) },
                        onMoveUp = { onMove(page.id, index - 1) },
                        onMoveDown = { onMove(page.id, index + 1) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAdd) {
                Text(stringResource(R.string.add_page))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun PageRow(
    index: Int,
    pageCount: Int,
    isCurrent: Boolean,
    onSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onSelect,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = stringResource(R.string.page_number, index + 1),
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
        TextButton(
            onClick = onMoveUp,
            enabled = index > 0
        ) {
            Text(stringResource(R.string.move_up))
        }
        TextButton(
            onClick = onMoveDown,
            enabled = index < pageCount - 1
        ) {
            Text(stringResource(R.string.move_down))
        }
    }
}
