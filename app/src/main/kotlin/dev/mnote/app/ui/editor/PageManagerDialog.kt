package dev.mnote.app.ui.editor

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary

@Composable
internal fun PageManagerDialog(
    pages: List<PageSummary>,
    currentPageId: PageId?,
    thumbnails: Map<PageId, ByteArray>,
    actions: PageManagerActions
) {
    AlertDialog(
        onDismissRequest = actions.onDismiss,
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
                        pageId = page.id,
                        index = index,
                        pageCount = pages.size,
                        isCurrent = page.id == currentPageId,
                        thumbnail = thumbnails[page.id],
                        actions = actions
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = actions.onAdd) {
                Text(stringResource(R.string.add_page))
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun PageRow(
    pageId: PageId,
    index: Int,
    pageCount: Int,
    isCurrent: Boolean,
    thumbnail: ByteArray?,
    actions: PageManagerActions
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PageThumbnail(thumbnail)
        Spacer(modifier = Modifier.width(8.dp))
        TextButton(
            onClick = { actions.onSelect(pageId) },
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
            onClick = { actions.onMove(pageId, index - 1) },
            enabled = index > 0
        ) {
            Text(stringResource(R.string.move_up))
        }
        TextButton(
            onClick = { actions.onMove(pageId, index + 1) },
            enabled = index < pageCount - 1
        ) {
            Text(stringResource(R.string.move_down))
        }
        IconButton(onClick = { menuExpanded = true }) {
            Text("⋮")
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.duplicate_page)) },
                onClick = {
                    menuExpanded = false
                    actions.onDuplicate(pageId)
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_page)) },
                enabled = pageCount > 1,
                onClick = {
                    menuExpanded = false
                    actions.onDelete(pageId)
                }
            )
        }
    }
}

@Composable
private fun PageThumbnail(bytes: ByteArray?) {
    val bitmap = remember(bytes) {
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    Box(
        modifier = Modifier
            .size(width = 80.dp, height = 56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(6.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
        }
    }
}
