@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mnote.app.R

private val InkColors = listOf(
    0xFF1A1A1A.toInt(),
    0xFFC62828.toInt(),
    0xFF1565C0.toInt(),
    0xFF2E7D32.toInt()
)

private val InkSizes = listOf(1.5f, 2.5f, 4.0f)

@Composable
fun EditorToolbar(
    toolConfig: InkToolConfig,
    onToolSelected: (DrawingTool) -> Unit,
    onColorSelected: (Int) -> Unit,
    onSizeSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DrawingTool.entries.forEach { entry ->
                TextButton(
                    onClick = { onToolSelected(entry) },
                    modifier = Modifier.semantics { selected = entry == toolConfig.tool }
                ) {
                    Text(
                        text = stringResource(entry.labelRes()),
                        color = if (entry == toolConfig.tool) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            InkColors.forEach { color ->
                ColorSwatch(
                    colorArgb = color,
                    selected = color == toolConfig.colorArgb,
                    label = stringResource(colorLabelRes(color)),
                    onClick = { onColorSelected(color) }
                )
            }

            InkSizes.forEach { size ->
                TextButton(
                    onClick = { onSizeSelected(size) },
                    modifier = Modifier.semantics { selected = size == toolConfig.sizePt }
                ) {
                    Text(
                        text = stringResource(sizeLabelRes(size)),
                        color = if (size == toolConfig.sizePt) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(colorArgb: Int, selected: Boolean, label: String, onClick: () -> Unit) {
    // The visual swatch stays compact, but the touch target is a full 48 dp.
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color(colorArgb))
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    shape = CircleShape
                )
        )
    }
}

private fun DrawingTool.labelRes(): Int = when (this) {
    DrawingTool.PEN -> R.string.tool_pen
    DrawingTool.HIGHLIGHTER -> R.string.tool_highlighter
    DrawingTool.ERASER -> R.string.tool_eraser
}

private fun colorLabelRes(colorArgb: Int): Int = when (colorArgb) {
    0xFFC62828.toInt() -> R.string.color_red
    0xFF1565C0.toInt() -> R.string.color_blue
    0xFF2E7D32.toInt() -> R.string.color_green
    else -> R.string.color_black
}

private fun sizeLabelRes(sizePt: Float): Int = when {
    sizePt <= 1.5f -> R.string.size_small
    sizePt >= 4f -> R.string.size_large
    else -> R.string.size_medium
}
