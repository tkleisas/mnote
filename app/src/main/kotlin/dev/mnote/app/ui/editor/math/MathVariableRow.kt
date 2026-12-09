package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mnote.app.R

private val commonVariables = listOf("x", "y", "a", "b", "n")

/**
 * Common variables that are otherwise only reachable through the system
 * keyboard. The italic labels make the row visually distinct from digits.
 */
@Composable
internal fun MathVariableRow(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = stringResource(R.string.math_editor_variables),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        commonVariables.forEach { variable ->
            val description = stringResource(R.string.math_editor_variable, variable)
            OutlinedButton(
                onClick = { onInsert(variable) },
                modifier = Modifier
                    .width(48.dp)
                    .height(44.dp)
                    .testTag("math-variable-$variable")
                    .semantics { contentDescription = description },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = variable,
                    fontSize = 18.sp,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}
