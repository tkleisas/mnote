@file:Suppress("MagicNumber")

package dev.mnote.app.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.mnote.app.R
import dev.mnote.present.server.PresentationScreenMode
import kotlinx.coroutines.delay

@Composable
fun PresenterBar(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onFocus: () -> Unit,
    onNotes: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .height(56.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresentationTimer(startedAtMillis = state.presentationStartedAtMillis)
            PresenterPageControls(state = state, viewModel = viewModel)
            PresenterAudienceControls(
                state = state,
                viewModel = viewModel,
                onFocus = onFocus,
                onNotes = onNotes
            )
        }
    }
}

@Composable
private fun PresentationTimer(startedAtMillis: Long?) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMillis) {
        nowMillis = System.currentTimeMillis()
        while (startedAtMillis != null) {
            delay(1_000)
            nowMillis = System.currentTimeMillis()
        }
    }
    val elapsedSeconds = if (startedAtMillis != null) {
        ((nowMillis - startedAtMillis) / 1_000).coerceAtLeast(0)
    } else {
        0
    }
    Text(
        text = formatElapsedSeconds(elapsedSeconds),
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.labelLarge
    )
}

@Composable
private fun PresenterPageControls(state: EditorUiState, viewModel: EditorViewModel) {
    val currentIndex = state.pages.indexOfFirst { it.id == state.page?.id }
    val previousPage = state.pages.getOrNull(currentIndex - 1)
    val nextPage = state.pages.getOrNull(currentIndex + 1)
    val pageNumber = if (currentIndex >= 0) currentIndex + 1 else 0

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.presenter_page, pageNumber, state.pages.size),
            style = MaterialTheme.typography.labelMedium
        )
        TextButton(
            onClick = { previousPage?.let { viewModel.selectPage(it.id) } },
            enabled = previousPage != null
        ) {
            Text(stringResource(R.string.presenter_previous))
        }
        TextButton(
            onClick = { nextPage?.let { viewModel.selectPage(it.id) } },
            enabled = nextPage != null
        ) {
            Text(stringResource(R.string.presenter_next))
        }
    }
}

@Composable
private fun PresenterAudienceControls(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onFocus: () -> Unit,
    onNotes: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TextButton(onClick = viewModel.presentation::toggleLaser) {
            Text(
                text = stringResource(
                    if (state.laserActive) R.string.laser_on else R.string.laser
                ),
                color = if (state.laserActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
        ScreenModeButton(
            label = R.string.presenter_show,
            selected = state.screenMode == PresentationScreenMode.CONTENT,
            onClick = { viewModel.presentation.setScreenMode(PresentationScreenMode.CONTENT) }
        )
        ScreenModeButton(
            label = R.string.presenter_blank,
            selected = state.screenMode == PresentationScreenMode.WHITE,
            onClick = { viewModel.presentation.setScreenMode(PresentationScreenMode.WHITE) }
        )
        ScreenModeButton(
            label = R.string.presenter_black,
            selected = state.screenMode == PresentationScreenMode.BLACK,
            onClick = { viewModel.presentation.setScreenMode(PresentationScreenMode.BLACK) }
        )
        TextButton(onClick = onNotes) {
            Text(stringResource(R.string.notes))
        }
        TextButton(onClick = onFocus) {
            Text(stringResource(R.string.focus_mode))
        }
        TextButton(onClick = viewModel.presentation::stop) {
            Text(stringResource(R.string.presentation_stop))
        }
    }
}

@Composable
private fun ScreenModeButton(label: Int, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = stringResource(label),
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}
