@file:Suppress("LongMethod")

package dev.mnote.app.ui.editor.plot

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.kernel.KernelPlotRange
import dev.mnote.core.kernel.KernelOperation

@Composable
internal fun KernelPlotDialog(
    sourceLatex: String,
    initialOperation: KernelOperation,
    onConfirm: (KernelPlotRange) -> Unit,
    onDismiss: () -> Unit
) {
    var surface3D by rememberSaveable {
        mutableStateOf(initialOperation == KernelOperation.PLOT_3D)
    }
    var xMin by rememberSaveable { mutableStateOf("-5") }
    var xMax by rememberSaveable { mutableStateOf("5") }
    var yMin by rememberSaveable { mutableStateOf("-5") }
    var yMax by rememberSaveable { mutableStateOf("5") }
    val rangeResult = remember(surface3D, xMin, xMax, yMin, yMax) {
        runCatching {
            if (surface3D) {
                KernelPlotRange(
                    xMin = xMin.toDouble(),
                    xMax = xMax.toDouble(),
                    yMin = yMin.toDouble(),
                    yMax = yMax.toDouble()
                )
            } else {
                KernelPlotRange(
                    xMin = xMin.toDouble(),
                    xMax = xMax.toDouble()
                )
            }
        }
    }
    val range = rangeResult.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.kernel_plot_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.kernel_plot_source, sourceLatex),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !surface3D,
                        onClick = { surface3D = false },
                        label = { Text(stringResource(R.string.plot_type_2d)) },
                        modifier = Modifier.testTag("kernel-plot-2d")
                    )
                    FilterChip(
                        selected = surface3D,
                        onClick = { surface3D = true },
                        label = { Text(stringResource(R.string.plot_type_3d)) },
                        modifier = Modifier.testTag("kernel-plot-3d")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        xMin,
                        { xMin = it },
                        R.string.plot_x_min,
                        Modifier
                            .weight(1f)
                            .testTag("kernel-plot-x-min")
                    )
                    NumberField(
                        xMax,
                        { xMax = it },
                        R.string.plot_x_max,
                        Modifier
                            .weight(1f)
                            .testTag("kernel-plot-x-max")
                    )
                }
                if (surface3D) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(
                            yMin,
                            { yMin = it },
                            R.string.plot_y_min,
                            Modifier
                                .weight(1f)
                                .testTag("kernel-plot-y-min")
                        )
                        NumberField(
                            yMax,
                            { yMax = it },
                            R.string.plot_y_max,
                            Modifier
                                .weight(1f)
                                .testTag("kernel-plot-y-max")
                        )
                    }
                }
                if (range == null) {
                    Text(
                        text = stringResource(R.string.kernel_plot_invalid_range),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = stringResource(R.string.kernel_plot_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { range?.let(onConfirm) },
                enabled = range != null,
                modifier = Modifier.testTag("kernel-plot-insert")
            ) {
                Text(stringResource(R.string.kernel_plot_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
