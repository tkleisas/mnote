@file:Suppress("LongMethod", "LongParameterList", "MagicNumber")

package dev.mnote.app.ui.editor.plot

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.plot.PlotRecompute
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotCamera3D
import dev.mnote.core.model.PlotCurve2D
import dev.mnote.core.model.PlotSeriesStyle
import dev.mnote.core.model.PlotSpec
import dev.mnote.core.model.PlotStyle
import dev.mnote.core.model.PlotSurfaceStyle

private val PRESET_COLORS = listOf(
    0xFF1565C0.toInt(),
    0xFFC62828.toInt(),
    0xFF2E7D32.toInt(),
    0xFF6A1B9A.toInt(),
    0xFFEF6C00.toInt(),
    0xFF00838F.toInt(),
    0xFF424242.toInt(),
    0xFF1A1A1A.toInt()
)

@Composable
internal fun PlotStyleDialog(
    plot: PlotBlock,
    onConfirm: (PlotBlock) -> Unit,
    onDismiss: () -> Unit,
    onBringToFront: () -> Unit = {},
    onSendToBack: () -> Unit = {},
    sourceMath: MathBlock? = null
) {
    var draft by remember(plot.id) { mutableStateOf(plot) }
    var recomputeError by remember(plot.id) { mutableStateOf<String?>(null) }
    val linked = draft.sourceMathId != null
    val sourceMatches = sourceMath != null && sourceMath.id == draft.sourceMathId
    val sourceStale = linked && (!sourceMatches || sourceMath?.latex != draft.sourceRevision)
    val spec = draft.spec
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plot_style_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.style.title.orEmpty(),
                    onValueChange = { value ->
                        draft = draft.copy(
                            style = draft.style.copy(title = value.takeIf { it.isNotBlank() })
                        )
                    },
                    label = { Text(stringResource(R.string.plot_title_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plot-style-title")
                )
                if (linked) {
                    if (!sourceMatches) {
                        Text(
                            text = stringResource(R.string.plot_source_missing),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        if (sourceStale) {
                            Text(
                                text = stringResource(R.string.plot_source_changed),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(
                            onClick = {
                                val source = sourceMath ?: return@TextButton
                                runCatching { PlotRecompute.recompute(draft, source) }
                                    .onSuccess {
                                        draft = it
                                        recomputeError = null
                                    }
                                    .onFailure {
                                        recomputeError = it.message
                                    }
                            },
                            modifier = Modifier.testTag("plot-recompute")
                        ) {
                            Text(stringResource(R.string.plot_recompute))
                        }
                    }
                    recomputeError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                ToggleRow(
                    label = stringResource(R.string.plot_show_axes),
                    checked = draft.style.showAxes,
                    onCheckedChange = { checked ->
                        draft = draft.copy(style = draft.style.copy(showAxes = checked))
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onBringToFront,
                        modifier = Modifier.testTag("plot-bring-front")
                    ) {
                        Text(stringResource(R.string.plot_bring_front))
                    }
                    TextButton(
                        onClick = onSendToBack,
                        modifier = Modifier.testTag("plot-send-back")
                    ) {
                        Text(stringResource(R.string.plot_send_back))
                    }
                }
                ToggleRow(
                    label = stringResource(R.string.plot_show_grid),
                    checked = draft.style.showGrid,
                    onCheckedChange = { checked ->
                        draft = draft.copy(style = draft.style.copy(showGrid = checked))
                    }
                )
                when (spec) {
                    is PlotSpec.Curve2D -> {
                        spec.series.forEachIndexed { index, series ->
                            Text(
                                text = series.label.ifBlank { "Series ${index + 1}" },
                                style = MaterialTheme.typography.titleSmall
                            )
                            ColorRow(
                                selected = series.style.colorArgb,
                                onSelect = { color ->
                                    draft = draft.withSeries(
                                        index,
                                        series.copy(style = series.style.copy(colorArgb = color))
                                    )
                                }
                            )
                            SliderRow(
                                label = stringResource(R.string.plot_line_width),
                                value = series.style.widthPt,
                                range = 0.5f..6f,
                                onValueChange = { width ->
                                    draft = draft.withSeries(
                                        index,
                                        series.copy(style = series.style.copy(widthPt = width))
                                    )
                                }
                            )
                        }
                    }

                    is PlotSpec.Surface3D -> {
                        ColorRow(
                            selected = spec.surfaceStyle.colorArgb,
                            onSelect = { color ->
                                draft = draft.copy(
                                    spec = spec.copy(
                                        surfaceStyle = spec.surfaceStyle.copy(colorArgb = color)
                                    )
                                )
                            }
                        )
                        SliderRow(
                            label = stringResource(R.string.plot_surface_opacity),
                            value = spec.surfaceStyle.opacity,
                            range = 0.05f..1f,
                            onValueChange = { opacity ->
                                draft = draft.copy(
                                    spec = spec.copy(
                                        surfaceStyle = spec.surfaceStyle.copy(opacity = opacity)
                                    )
                                )
                            }
                        )
                        ToggleRow(
                            label = stringResource(R.string.plot_wireframe),
                            checked = spec.surfaceStyle.wireframe,
                            onCheckedChange = { checked ->
                                draft = draft.copy(
                                    spec = spec.copy(
                                        surfaceStyle = spec.surfaceStyle.copy(wireframe = checked)
                                    )
                                )
                            }
                        )
                        SliderRow(
                            label = stringResource(R.string.plot_camera_yaw),
                            value = spec.camera.yawDegrees,
                            range = -180f..180f,
                            onValueChange = { yaw ->
                                draft = draft.copy(
                                    spec = spec.copy(camera = spec.camera.copy(yawDegrees = yaw))
                                )
                            }
                        )
                        SliderRow(
                            label = stringResource(R.string.plot_camera_pitch),
                            value = spec.camera.pitchDegrees,
                            range = -85f..85f,
                            onValueChange = { pitch ->
                                draft = draft.copy(
                                    spec = spec.copy(camera = spec.camera.copy(pitchDegrees = pitch))
                                )
                            }
                        )
                        SliderRow(
                            label = stringResource(R.string.plot_camera_zoom),
                            value = spec.camera.zoom,
                            range = 0.4f..3f,
                            onValueChange = { zoom ->
                                draft = draft.copy(
                                    spec = spec.copy(camera = spec.camera.copy(zoom = zoom))
                                )
                            }
                        )
                        TextButton(
                            onClick = {
                                draft = draft.copy(
                                    spec = spec.copy(camera = PlotCamera3D())
                                )
                            },
                            modifier = Modifier.testTag("plot-camera-reset")
                        ) {
                            Text(stringResource(R.string.plot_camera_reset))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(draft) },
                modifier = Modifier.testTag("plot-style-apply")
            ) {
                Text(stringResource(R.string.plot_apply_style))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Suppress("ReturnCount")
private fun PlotBlock.withSeries(index: Int, series: PlotCurve2D): PlotBlock {
    val current = spec as? PlotSpec.Curve2D ?: return this
    val updated = current.series.toMutableList()
    if (index !in updated.indices) return this
    updated[index] = series
    return copy(spec = current.copy(series = updated))
}

@Composable
private fun ColorRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PRESET_COLORS.forEach { color ->
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .then(
                        if (color == selected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .testTag("plot-color-$color")
                    .clickable { onSelect(color) }
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(text = "$label: ${"%.1f".format(value)}", style = MaterialTheme.typography.bodySmall)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Suppress("unused")
private fun emptyStyle(): PlotStyle = PlotStyle()
