package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mnote.app.R

private data class NumberKey(val label: String, val inserted: String, val tag: String, val description: String)

/**
 * Always-visible numeric entry strip for the visual math editor.
 *
 * Keeping digits outside the category palette means entering an exponent or a
 * decimal coefficient does not require opening the Android keyboard or losing
 * the current palette category.
 */
@Composable
internal fun MathNumberRow(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val decimalPoint = stringResource(R.string.math_editor_decimal_point)
    val decimalComma = stringResource(R.string.math_editor_decimal_comma)
    val minus = stringResource(R.string.math_editor_minus)
    val keys = remember(decimalPoint, decimalComma, minus) {
        listOf(
            numberKey("1"), numberKey("2"), numberKey("3"),
            numberKey("4"), numberKey("5"), numberKey("6"),
            numberKey("7"), numberKey("8"), numberKey("9"),
            numberKey("0"),
            NumberKey(".", ".", "math-number-decimal-point", decimalPoint),
            NumberKey(",", ",", "math-number-decimal-comma", decimalComma),
            NumberKey("−", "-", "math-number-minus", minus)
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        keys.forEach { key ->
            OutlinedButton(
                onClick = { onInsert(key.inserted) },
                modifier = Modifier
                    .width(42.dp)
                    .height(44.dp)
                    .testTag(key.tag)
                    .semantics { contentDescription = key.description },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(text = key.label, fontSize = 17.sp)
            }
        }
    }
}

private fun numberKey(digit: String): NumberKey = NumberKey(digit, digit, "math-number-$digit", digit)
