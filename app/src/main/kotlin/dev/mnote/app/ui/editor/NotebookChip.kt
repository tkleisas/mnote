@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.settings.NotebookChipMode

@Composable
internal fun NotebookChip(
    title: String,
    mode: NotebookChipMode,
    actions: NotebookChipActions,
    modifier: Modifier = Modifier
) {
    var expanded by remember(mode) {
        mutableStateOf(mode == NotebookChipMode.EXPANDED)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        if (expanded) {
            ExpandedNotebookChip(
                title = title,
                actions = actions,
                onCollapse = { expanded = false },
                collapseAfterAction = mode == NotebookChipMode.COMPACT
            )
        } else {
            CompactNotebookChip(
                title = title,
                onExpand = { expanded = true }
            )
        }
    }
}

@Composable
private fun CompactNotebookChip(title: String, onExpand: () -> Unit) {
    val menuDescription = stringResource(R.string.notebook_menu)
    Row(
        modifier = Modifier.height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.ifBlank { stringResource(R.string.app_name) },
            modifier = Modifier
                .widthIn(max = 220.dp)
                .padding(start = 16.dp, end = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TextButton(
            onClick = onExpand,
            modifier = Modifier.semantics { contentDescription = menuDescription },
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            Text("☰")
        }
    }
}

@Composable
private fun ExpandedNotebookChip(
    title: String,
    actions: NotebookChipActions,
    onCollapse: () -> Unit,
    collapseAfterAction: Boolean
) {
    val collapseDescription = stringResource(R.string.notebook_collapse)
    fun run(action: () -> Unit) {
        action()
        if (collapseAfterAction) onCollapse()
    }
    Row(
        modifier = Modifier.height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = { run(actions.onBack) }) {
            Text(stringResource(R.string.back))
        }
        Text(
            text = title.ifBlank { stringResource(R.string.app_name) },
            modifier = Modifier
                .widthIn(max = 220.dp)
                .padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { run(actions.onPages) }) {
                Text(stringResource(R.string.pages_title))
            }
            TextButton(onClick = { run(actions.onMath) }) {
                Text(stringResource(R.string.math_action))
            }
            TextButton(onClick = { run(actions.onPlot) }) {
                Text(stringResource(R.string.plot_action))
            }
            TextButton(onClick = { run(actions.onNotes) }) {
                Text(stringResource(R.string.notes))
            }
            TextButton(onClick = { run(actions.onPresent) }) {
                Text(stringResource(R.string.present))
            }
            TextButton(onClick = { run(actions.onExport) }) {
                Text(stringResource(R.string.export_pdf))
            }
            TextButton(onClick = { run(actions.onExportPng) }) {
                Text(stringResource(R.string.export_png))
            }
            TextButton(onClick = { run(actions.onFocus) }) {
                Text(stringResource(R.string.focus_mode))
            }
            TextButton(
                onClick = onCollapse,
                modifier = Modifier.semantics { contentDescription = collapseDescription },
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text("⌃")
            }
        }
    }
}
