@file:Suppress("LongMethod", "LongParameterList", "MagicNumber")

package dev.mnote.app.ui.editor.plot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.plot.PlotFactory
import dev.mnote.app.plot.PlotRenderer
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.Page
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.PlotSpec
import java.time.Instant

private enum class PlotMode { CURVE_2D, SURFACE_3D }

@Composable
internal fun PlotDialog(
    page: Page,
    onConfirm: (NewPlotBlock) -> Unit,
    onDismiss: () -> Unit,
    initialExpression: String? = null,
    sourceMathId: ItemId? = null,
    sourceRevision: String? = null
) {
    var mode by rememberSaveable { mutableStateOf(PlotMode.CURVE_2D) }
    var expression by rememberSaveable(initialExpression) {
        mutableStateOf(initialExpression ?: "sin(x)")
    }
    var xMin by rememberSaveable { mutableStateOf("-5") }
    var xMax by rememberSaveable { mutableStateOf("5") }
    var yMin by rememberSaveable { mutableStateOf("-5") }
    var yMax by rememberSaveable { mutableStateOf("5") }
    var title by rememberSaveable { mutableStateOf("") }
    val specResult = remember(mode, expression, xMin, xMax, yMin, yMax) {
        runCatching {
            if (mode == PlotMode.CURVE_2D) {
                PlotFactory.curve2D(
                    expressionText = expression,
                    xMin = xMin.toDouble(),
                    xMax = xMax.toDouble()
                )
            } else {
                PlotFactory.surface3D(
                    expressionText = expression,
                    xMin = xMin.toDouble(),
                    xMax = xMax.toDouble(),
                    yMin = yMin.toDouble(),
                    yMax = yMax.toDouble()
                )
            }
        }
    }
    val spec = specResult.getOrNull()
    val error = specResult.exceptionOrNull()?.message
    val plotWidth = page.spec.widthPt * if (mode == PlotMode.CURVE_2D) 0.58f else 0.52f
    val plotHeight = page.spec.heightPt * if (mode == PlotMode.CURVE_2D) 0.4f else 0.45f
    val style = remember(title) { PlotFactory.defaultStyle(title) }
    val preview = remember(spec, mode, plotWidth, plotHeight, style) {
        spec?.let {
            PlotBlock(
                id = ItemId("plot-preview"),
                z = 0,
                x = 0f,
                y = 0f,
                width = 200f,
                height = if (mode == PlotMode.CURVE_2D) 140f else 150f,
                spec = it,
                style = style,
                createdAt = Instant.EPOCH
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plot_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == PlotMode.CURVE_2D,
                        onClick = { mode = PlotMode.CURVE_2D },
                        label = { Text(stringResource(R.string.plot_type_2d)) },
                        modifier = Modifier.testTag("plot-type-2d")
                    )
                    FilterChip(
                        selected = mode == PlotMode.SURFACE_3D,
                        onClick = { mode = PlotMode.SURFACE_3D },
                        label = { Text(stringResource(R.string.plot_type_3d)) },
                        modifier = Modifier.testTag("plot-type-3d")
                    )
                }
                OutlinedTextField(
                    value = expression,
                    onValueChange = { expression = it },
                    label = { Text(stringResource(R.string.plot_expression)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plot-expression")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(xMin, { xMin = it }, R.string.plot_x_min, Modifier.weight(1f))
                    NumberField(xMax, { xMax = it }, R.string.plot_x_max, Modifier.weight(1f))
                }
                if (mode == PlotMode.SURFACE_3D) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(
                            yMin,
                            { yMin = it },
                            R.string.plot_y_min,
                            Modifier.weight(1f)
                        )
                        NumberField(
                            yMax,
                            { yMax = it },
                            R.string.plot_y_max,
                            Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.plot_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (preview != null) {
                    PlotPreview(preview)
                }
                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = stringResource(
                        if (mode == PlotMode.CURVE_2D) {
                            R.string.plot_help_2d
                        } else {
                            R.string.plot_help_3d
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val confirmedSpec = spec ?: return@TextButton
                    val width = plotWidth
                    val height = plotHeight
                    onConfirm(
                        NewPlotBlock(
                            x = (page.spec.widthPt - width) / 2f,
                            y = (page.spec.heightPt - height) / 2f,
                            width = width,
                            height = height,
                            spec = confirmedSpec,
                            style = style,
                            sourceMathId = sourceMathId,
                            sourceRevision = sourceRevision
                        )
                    )
                },
                enabled = spec != null,
                modifier = Modifier.testTag("plot-insert")
            ) {
                Text(stringResource(R.string.plot_insert))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun NumberField(value: String, onValueChange: (String) -> Unit, label: Int, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        modifier = modifier
    )
}

@Composable
private fun PlotPreview(plot: PlotBlock) {
    val density = LocalDensity.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
    ) {
        val scale = density.density
        PlotRenderer.draw(
            canvas = drawContext.canvas.nativeCanvas,
            block = plot.copy(
                width = size.width / scale,
                height = size.height / scale
            ),
            scale = scale
        )
    }
}
