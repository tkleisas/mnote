package dev.mnote.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.mnote.app.R
import dev.mnote.app.ui.editor.ink.PageInkSurface
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository

@Composable
fun EditorScreen(notebookId: NotebookId, repository: NotebookRepository, onBack: () -> Unit) {
    val viewModel: EditorViewModel = viewModel(
        key = "editor-${notebookId.value}",
        factory = EditorViewModel.factory(notebookId, repository)
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            EditorTopBar(
                title = state.notebookTitle,
                isSaving = state.isSaving,
                onBack = onBack
            )
        }
    ) { padding ->
        EditorBody(
            state = state,
            onRetry = viewModel::load,
            onStrokeFinished = viewModel::saveStroke,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTopBar(title: String, isSaving: Boolean, onBack: () -> Unit) {
    Column {
        TopAppBar(
            title = {
                Text(
                    text = title.ifBlank { stringResource(R.string.app_name) }
                )
            },
            navigationIcon = {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back))
                }
            }
        )
        if (isSaving) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun EditorBody(
    state: EditorUiState,
    onRetry: () -> Unit,
    onStrokeFinished: (NewInkStroke) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val page = state.page
        when {
            state.isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )

            page == null -> EditorLoadFailure(
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center)
            )

            else -> PageInkSurface(
                page = page,
                onStrokeFinished = onStrokeFinished,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (page != null && state.error == EditorError.SAVE_FAILED) {
            Text(
                text = stringResource(R.string.error_save),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun EditorLoadFailure(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.error_editor_load),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.retry))
        }
    }
}
