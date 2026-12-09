package dev.mnote.app.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mnote.app.R

@Composable
internal fun SpeakerNotesCard(notes: String, pageNumber: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (notes.isBlank()) return
    val editDescription = stringResource(R.string.speaker_notes_edit)
    Surface(
        modifier = modifier
            .width(340.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = editDescription },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.speaker_notes_label, pageNumber),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = notes,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}
