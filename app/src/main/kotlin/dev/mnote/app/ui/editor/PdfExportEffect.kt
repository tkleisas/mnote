package dev.mnote.app.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import dev.mnote.app.R

@Composable
internal fun rememberPdfExportLauncher(onExport: (Uri) -> Unit): ActivityResultLauncher<String> =
    rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            onExport(uri)
        }
    }

@Composable
internal fun rememberPngExportLauncher(onExport: (Uri) -> Unit): ActivityResultLauncher<String> =
    rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) {
            onExport(uri)
        }
    }

@Composable
internal fun PdfExportSnackbarEffect(
    status: ExportStatus,
    snackbarHostState: SnackbarHostState,
    onConsumed: () -> Unit
) {
    val successMessage = stringResource(R.string.pdf_exported)
    val failureMessage = stringResource(R.string.pdf_export_failed)

    LaunchedEffect(status) {
        when (status) {
            ExportStatus.SUCCESS -> {
                snackbarHostState.showSnackbar(successMessage)
                onConsumed()
            }

            ExportStatus.FAILED -> {
                snackbarHostState.showSnackbar(failureMessage)
                onConsumed()
            }

            else -> Unit
        }
    }
}

@Composable
internal fun PngExportSnackbarEffect(
    status: ExportStatus,
    snackbarHostState: SnackbarHostState,
    onConsumed: () -> Unit
) {
    val successMessage = stringResource(R.string.png_exported)
    val failureMessage = stringResource(R.string.png_export_failed)

    LaunchedEffect(status) {
        when (status) {
            ExportStatus.SUCCESS -> {
                snackbarHostState.showSnackbar(successMessage)
                onConsumed()
            }

            ExportStatus.FAILED -> {
                snackbarHostState.showSnackbar(failureMessage)
                onConsumed()
            }

            else -> Unit
        }
    }
}

internal fun suggestedPdfName(title: String): String {
    val base = title
        .ifBlank { "mnote" }
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    return "$base.pdf"
}

internal fun suggestedPngName(title: String): String {
    val base = title
        .ifBlank { "mnote" }
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    return "$base.png"
}
