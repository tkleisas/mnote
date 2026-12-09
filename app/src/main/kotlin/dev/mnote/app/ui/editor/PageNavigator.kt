package dev.mnote.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mnote.app.R

private const val PILL_RADIUS_PERCENT = 50

@Composable
internal fun PageNavigator(
    currentIndex: Int,
    pageCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previousDescription = stringResource(R.string.page_previous)
    val nextDescription = stringResource(R.string.page_next)
    val addDescription = stringResource(R.string.page_add)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = PILL_RADIUS_PERCENT),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            TextButton(
                onClick = onPrevious,
                enabled = currentIndex > 0,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .testTag("page-previous")
                    .semantics { contentDescription = previousDescription }
            ) {
                Text("‹", style = MaterialTheme.typography.titleLarge)
            }
            Text(
                text = stringResource(
                    R.string.page_indicator,
                    currentIndex + 1,
                    pageCount
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("page-indicator")
            )
            TextButton(
                onClick = onNext,
                enabled = currentIndex < pageCount - 1,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .testTag("page-next")
                    .semantics { contentDescription = nextDescription }
            ) {
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
            TextButton(
                onClick = onAdd,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .testTag("page-add")
                    .semantics { contentDescription = addDescription }
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
