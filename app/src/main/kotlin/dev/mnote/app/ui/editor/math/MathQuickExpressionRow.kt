package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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

private data class OperatorKey(val label: String, val inserted: String, val tag: String, val descriptionRes: Int)

private val commonOperators = listOf(
    OperatorKey("+", "+", "math-operator-plus", R.string.math_editor_operator_plus),
    OperatorKey("−", "-", "math-operator-minus", R.string.math_editor_minus),
    OperatorKey("=", "=", "math-operator-equals", R.string.math_editor_operator_equals),
    OperatorKey(
        "(",
        "(",
        "math-operator-open-paren",
        R.string.math_editor_operator_open_paren
    ),
    OperatorKey(
        ")",
        ")",
        "math-operator-close-paren",
        R.string.math_editor_operator_close_paren
    )
)

/**
 * Quick expression keys for variables and common operators.
 *
 * Variables and operators share one row so portrait mode keeps enough height
 * for the palette. Digits stay on their own row above.
 */
@Composable
internal fun MathQuickExpressionRow(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        commonVariables.forEach { variable ->
            val description = stringResource(R.string.math_editor_variable, variable)
            OutlinedButton(
                onClick = { onInsert(variable) },
                modifier = Modifier
                    .width(44.dp)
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

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(24.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )

        commonOperators.forEach { operator ->
            val description = stringResource(operator.descriptionRes)
            OutlinedButton(
                onClick = { onInsert(operator.inserted) },
                modifier = Modifier
                    .width(44.dp)
                    .height(44.dp)
                    .testTag(operator.tag)
                    .semantics { contentDescription = description },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(text = operator.label, fontSize = 18.sp)
            }
        }
    }
}
