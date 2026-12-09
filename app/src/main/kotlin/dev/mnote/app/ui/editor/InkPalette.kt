@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mnote.app.R

internal val InkColors = listOf(
    0xFF1A1A1A.toInt(),
    0xFFC62828.toInt(),
    0xFF1565C0.toInt(),
    0xFF2E7D32.toInt()
)

internal val InkSizes = listOf(1.5f, 2.5f, 4.0f)

@Composable
internal fun InkColorSwatch(colorArgb: Int, selected: Boolean, label: String, onClick: () -> Unit) {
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

@Suppress("CyclomaticComplexMethod")
internal fun DrawingTool.labelRes(): Int = when (this) {
    DrawingTool.PEN -> R.string.tool_pen
    DrawingTool.HIGHLIGHTER -> R.string.tool_highlighter
    DrawingTool.ERASER -> R.string.tool_eraser
    DrawingTool.LASSO -> R.string.tool_lasso
    DrawingTool.PAN -> R.string.tool_pan
    DrawingTool.SELECT -> R.string.tool_select
    DrawingTool.EDIT_POINTS -> R.string.tool_edit_points
    DrawingTool.LINE -> R.string.tool_line
    DrawingTool.ARROW -> R.string.tool_arrow
    DrawingTool.RECTANGLE -> R.string.tool_rectangle
    DrawingTool.ELLIPSE -> R.string.tool_ellipse
    DrawingTool.CIRCLE -> R.string.tool_circle
    DrawingTool.POLYGON -> R.string.tool_polygon
    DrawingTool.ARC -> R.string.tool_arc
    DrawingTool.ANGLE -> R.string.tool_angle
    DrawingTool.POINT -> R.string.tool_point
    DrawingTool.LABEL -> R.string.tool_label
}

internal fun colorLabelRes(colorArgb: Int): Int = when (colorArgb) {
    0xFFC62828.toInt() -> R.string.color_red
    0xFF1565C0.toInt() -> R.string.color_blue
    0xFF2E7D32.toInt() -> R.string.color_green
    else -> R.string.color_black
}

internal fun sizeLabelRes(sizePt: Float): Int = when {
    sizePt <= 1.5f -> R.string.size_small
    sizePt >= 4f -> R.string.size_large
    else -> R.string.size_medium
}

internal fun sizeShortLabelRes(sizePt: Float): Int = when {
    sizePt <= 1.5f -> R.string.size_short_small
    sizePt >= 4f -> R.string.size_short_large
    else -> R.string.size_short_medium
}
