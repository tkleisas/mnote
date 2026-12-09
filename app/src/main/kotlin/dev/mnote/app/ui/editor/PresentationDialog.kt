package dev.mnote.app.ui.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.app.presentation.PresentationQrCode

@Composable
fun PresentationDialog(
    state: PresentationUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRefreshAddress: () -> Unit,
    onDismiss: () -> Unit
) {
    val running = state as? PresentationUiState.Running
    LaunchedEffect(Unit) { onRefreshAddress() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (running != null) R.string.presentation_live else R.string.present
                )
            )
        },
        text = { PresentationContent(state = state, onRefreshAddress = onRefreshAddress) },
        confirmButton = {
            when (state) {
                PresentationUiState.Idle,
                PresentationUiState.Failed -> TextButton(onClick = onStart) {
                    Text(stringResource(R.string.presentation_start))
                }

                PresentationUiState.Starting -> Unit

                is PresentationUiState.Running -> TextButton(onClick = onStop) {
                    Text(stringResource(R.string.presentation_stop))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
fun PresentationAccessDialog(onAllow: () -> Unit, onDeny: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDeny,
        title = { Text(stringResource(R.string.presentation_access_title)) },
        text = { Text(stringResource(R.string.presentation_access_body)) },
        confirmButton = {
            TextButton(onClick = onAllow) {
                Text(stringResource(R.string.allow))
            }
        },
        dismissButton = {
            TextButton(onClick = onDeny) {
                Text(stringResource(R.string.deny))
            }
        }
    )
}

@Composable
private fun PresentationContent(state: PresentationUiState, onRefreshAddress: () -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (state) {
            PresentationUiState.Idle -> Text(stringResource(R.string.presentation_intro))

            PresentationUiState.Starting -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(stringResource(R.string.presentation_starting))
            }

            is PresentationUiState.Running -> {
                Text(stringResource(R.string.presentation_url_hint))
                SelectionContainer {
                    Text(
                        text = state.url,
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                val qrCode = remember(state.url) { PresentationQrCode.image(state.url) }
                Image(
                    bitmap = qrCode,
                    contentDescription = stringResource(R.string.presentation_qr),
                    modifier = Modifier
                        .size(200.dp)
                        .background(Color.White)
                        .padding(8.dp)
                )
                Text(
                    text = stringResource(R.string.presentation_qr_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = onRefreshAddress) {
                    Text(stringResource(R.string.presentation_refresh_address))
                }
                Text(
                    text = stringResource(R.string.presentation_refresh_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = stringResource(R.string.presentation_keep_open),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            PresentationUiState.Failed -> {
                Text(stringResource(R.string.presentation_error))
                Text(
                    text = stringResource(R.string.presentation_network_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
