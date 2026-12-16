@file:Suppress("TooManyFunctions")

package dev.mnote.app.ui.settings

import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mnote.app.R
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.perf.InkPageBenchmark
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.recognition.RecognitionSampleRecorder
import dev.mnote.app.settings.MathEditorMode
import dev.mnote.app.settings.NotebookChipMode
import dev.mnote.app.settings.PaletteMode
import dev.mnote.app.settings.PaletteSide
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.core.model.PageFormat
import dev.mnote.core.model.PageOrientation
import dev.mnote.core.model.PageTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    mathRecognitionService: MathRecognitionService,
    kernelService: KernelService = KernelService(),
    onBack: () -> Unit
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(repository, mathRecognitionService, kernelService)
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        SettingsContent(
            state = state,
            viewModel = viewModel,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@Composable
private fun SettingsContent(state: SettingsUiState, viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        PageSetupSettings(state = state, viewModel = viewModel)
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))
        MathEditorSettings(state = state, viewModel = viewModel)
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))
        KernelSettings(state = state, viewModel = viewModel)
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))
        RecognitionSettings(state = state, viewModel = viewModel)
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))
        ChromeSettings(state = state, viewModel = viewModel)
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(24.dp))
        AboutSettings()
        DeveloperSettings()
    }
}

@Composable
private fun PageSetupSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSection(title = stringResource(R.string.page_orientation)) {
        PageOrientation.entries.forEach { orientation ->
            SettingsOption(
                label = stringResource(orientation.labelRes()),
                selected = state.pageSetup.orientation == orientation,
                onClick = { viewModel.setOrientation(orientation) }
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    SettingsSection(title = stringResource(R.string.page_size)) {
        PageFormat.entries.forEach { format ->
            SettingsOption(
                label = stringResource(format.labelRes()),
                selected = state.pageSetup.format == format,
                onClick = { viewModel.setPageFormat(format) }
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    SettingsSection(title = stringResource(R.string.page_template)) {
        PageTemplate.entries.forEach { template ->
            SettingsOption(
                label = stringResource(template.labelRes()),
                selected = state.pageTemplate == template,
                onClick = { viewModel.setPageTemplate(template) }
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = stringResource(R.string.settings_applies_new),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.settings_existing_notes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MathEditorSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSection(title = stringResource(R.string.settings_math_editor_title)) {
        Text(
            text = stringResource(R.string.settings_math_editor_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        MathEditorMode.entries.forEach { mode ->
            SettingsOption(
                label = stringResource(mode.labelRes()),
                selected = state.mathEditorMode == mode,
                onClick = { viewModel.setMathEditorMode(mode) }
            )
        }
    }
}

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
private fun KernelSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    var showConsent by remember { mutableStateOf(false) }
    SettingsSection(title = stringResource(R.string.settings_kernel_title)) {
        Text(
            text = stringResource(R.string.settings_kernel_body),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.settings_kernel_offline),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (state.kernel.active) viewModel.disableKernel() else showConsent = true
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_kernel_toggle),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = state.kernel.active,
                onCheckedChange = { checked ->
                    if (checked) showConsent = true else viewModel.disableKernel()
                },
                modifier = Modifier.testTag("kernel-enabled-switch")
            )
        }
        Text(
            text = stringResource(
                if (state.kernel.active) {
                    R.string.settings_kernel_enabled
                } else {
                    R.string.settings_kernel_disabled
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.kernel.active) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = viewModel::runKernelDiagnostic,
                enabled = !state.kernelDiagnosticRunning,
                modifier = Modifier.testTag("kernel-diagnostic-button")
            ) {
                Text(
                    stringResource(
                        if (state.kernelDiagnosticRunning) {
                            R.string.settings_kernel_diagnostic_running
                        } else {
                            R.string.settings_kernel_diagnostic
                        }
                    )
                )
            }
            state.kernelDiagnostic?.let { report ->
                Spacer(modifier = Modifier.height(8.dp))
                val success = report.available && report.errorKind == null
                val text = if (success) {
                    stringResource(
                        R.string.settings_kernel_diagnostic_success,
                        report.adapterId ?: "?",
                        report.latencyMillis ?: 0L,
                        report.operations.size
                    )
                } else {
                    stringResource(
                        R.string.settings_kernel_diagnostic_failure,
                        report.message ?: report.errorKind?.name ?: "unavailable"
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (success) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.testTag("kernel-diagnostic-result")
                )
                report.resultLatex?.takeIf { success }?.let { latex ->
                    Text(
                        text = stringResource(R.string.settings_kernel_diagnostic_result, latex),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text(stringResource(R.string.settings_kernel_consent_title)) },
            text = { Text(stringResource(R.string.settings_kernel_consent_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConsent = false
                        viewModel.enableKernelWithConsent()
                    },
                    modifier = Modifier.testTag("kernel-consent-confirm")
                ) {
                    Text(stringResource(R.string.settings_kernel_consent_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsent = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun RecognitionSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    var confirmDelete by remember { mutableStateOf(false) }
    SettingsSection(title = stringResource(R.string.settings_recognition_title)) {
        Text(
            text = stringResource(R.string.settings_recognition_body),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (state.recognitionModelInstalled) {
                    R.string.settings_recognition_installed
                } else {
                    R.string.settings_recognition_missing
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.recognitionModelInstalled) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { confirmDelete = true },
                enabled = !state.recognitionModelBusy
            ) {
                Text(stringResource(R.string.settings_recognition_delete))
            }
        }
        if (state.recognitionModelError) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_recognition_delete_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
    if (confirmDelete) {
        RecognitionDeleteDialog(
            onConfirm = {
                confirmDelete = false
                viewModel.deleteRecognitionModel()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun RecognitionDeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_recognition_delete_title)) },
        text = { Text(stringResource(R.string.settings_recognition_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete))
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
private fun ChromeSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSection(title = stringResource(R.string.settings_chrome_title)) {
        Text(
            text = stringResource(R.string.settings_chrome_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))
        ChromeChoiceSettings(state = state, viewModel = viewModel)

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.setHideSystemBars(!state.chrome.hideSystemBars) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_hide_system_bars),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = state.chrome.hideSystemBars,
                onCheckedChange = viewModel::setHideSystemBars
            )
        }

        TextButton(onClick = viewModel::resetPalettePosition) {
            Text(stringResource(R.string.reset_palette_position))
        }
    }
}

@Composable
private fun ChromeChoiceSettings(state: SettingsUiState, viewModel: SettingsViewModel) {
    Text(
        text = stringResource(R.string.palette_placement_title),
        style = MaterialTheme.typography.titleSmall
    )
    PaletteMode.entries.forEach { mode ->
        SettingsOption(
            label = stringResource(mode.labelRes()),
            selected = state.chrome.paletteMode == mode,
            onClick = { viewModel.setPaletteMode(mode) }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.palette_side_title),
        style = MaterialTheme.typography.titleSmall
    )
    PaletteSide.entries.forEach { side ->
        SettingsOption(
            label = stringResource(side.labelRes()),
            selected = state.chrome.paletteSide == side,
            onClick = { viewModel.setPaletteSide(side) }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.notebook_chip_title),
        style = MaterialTheme.typography.titleSmall
    )
    NotebookChipMode.entries.forEach { mode ->
        SettingsOption(
            label = stringResource(mode.labelRes()),
            selected = state.chrome.notebookChipMode == mode,
            onClick = { viewModel.setNotebookChipMode(mode) }
        )
    }
}

@Composable
private fun AboutSettings() {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            (info.versionName ?: "?") to PackageInfoCompat.getLongVersionCode(info)
        }.getOrDefault("?" to 0L)
    }

    SettingsSection(title = stringResource(R.string.about_title)) {
        Text(
            text = stringResource(R.string.about_version, version.first, version.second),
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_license),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.about_recognition_model),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.about_credits_title),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_credit_software),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = stringResource(R.string.about_credit_product),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun DeveloperSettings() {
    val context = LocalContext.current
    val debuggable = remember(context) {
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }
    if (!debuggable) return
    var result by remember { mutableStateOf<InkPageBenchmark.Result?>(null) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider()
    Spacer(modifier = Modifier.height(24.dp))
    SettingsSection(title = stringResource(R.string.developer_title)) {
        Text(
            text = stringResource(R.string.ink_benchmark_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                running = true
                scope.launch {
                    result = withContext(Dispatchers.Default) {
                        InkPageBenchmark.run()
                    }
                    running = false
                }
            },
            enabled = !running
        ) {
            Text(
                stringResource(
                    if (running) R.string.benchmark_running else R.string.run_ink_benchmark
                )
            )
        }
        result?.let { benchmark ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.ink_benchmark_result,
                    benchmark.strokes,
                    benchmark.decodeMillis,
                    benchmark.cacheMillis,
                    benchmark.totalMillis,
                    benchmark.bitmap
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        RecognitionSampleSettings(context = context, scope = scope)
    }
}

@Composable
private fun RecognitionSampleSettings(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope) {
    val recorder = remember(context) { RecognitionSampleRecorder(context) }
    var enabled by remember { mutableStateOf(recorder.isEnabled()) }
    var hasSamples by remember { mutableStateOf(recorder.hasSamples()) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { recorder.export(uri) }
            }
        }
    }

    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider()
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.settings_samples_title),
        style = MaterialTheme.typography.titleSmall
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.settings_samples_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.settings_samples_toggle),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = enabled,
            onCheckedChange = {
                recorder.setEnabled(it)
                enabled = it
                hasSamples = recorder.hasSamples()
            }
        )
    }
    Button(
        onClick = { exportLauncher.launch("mnote-recognition-samples.zip") },
        enabled = hasSamples
    ) {
        Text(stringResource(R.string.settings_samples_export))
    }
    TextButton(
        onClick = {
            recorder.clear()
            enabled = false
            hasSamples = false
        }
    ) {
        Text(stringResource(R.string.settings_samples_clear))
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium
    )
    Spacer(modifier = Modifier.height(8.dp))
    content()
}

@Composable
private fun SettingsOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

private fun PageOrientation.labelRes(): Int = when (this) {
    PageOrientation.PORTRAIT -> R.string.orientation_portrait
    PageOrientation.LANDSCAPE -> R.string.orientation_landscape
}

private fun PageFormat.labelRes(): Int = when (this) {
    PageFormat.A4 -> R.string.page_size_a4
    PageFormat.SLIDE_16_10 -> R.string.page_size_16_10
    PageFormat.SLIDE_16_9 -> R.string.page_size_16_9
}

private fun PageTemplate.labelRes(): Int = when (this) {
    PageTemplate.BLANK -> R.string.template_blank
    PageTemplate.DOTTED -> R.string.template_dotted
    PageTemplate.GRID -> R.string.template_grid
    PageTemplate.LINED -> R.string.template_lined
    PageTemplate.AXES -> R.string.template_axes
}

private fun MathEditorMode.labelRes(): Int = when (this) {
    MathEditorMode.VISUAL -> R.string.math_editor_visual
    MathEditorMode.LATEX -> R.string.math_editor_latex
}

private fun PaletteMode.labelRes(): Int = when (this) {
    PaletteMode.EDGE_SNAP -> R.string.palette_mode_edge
    PaletteMode.FLOATING -> R.string.palette_mode_floating
    PaletteMode.DOCKED -> R.string.palette_mode_docked
}

private fun PaletteSide.labelRes(): Int = when (this) {
    PaletteSide.LEFT -> R.string.palette_side_left
    PaletteSide.RIGHT -> R.string.palette_side_right
}

private fun NotebookChipMode.labelRes(): Int = when (this) {
    NotebookChipMode.EXPANDED -> R.string.notebook_chip_expanded
    NotebookChipMode.COMPACT -> R.string.notebook_chip_compact
}
