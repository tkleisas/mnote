package dev.mnote.app.ui.editor

import dev.mnote.app.logging.AppLogger
import dev.mnote.present.server.LiveInkEvent
import dev.mnote.present.server.PresentationPageState
import dev.mnote.present.server.PresentationScreenMode
import dev.mnote.present.server.PresentationServer
import dev.mnote.present.server.PresentationSnapshot
import dev.mnote.present.server.PresentationSnapshotProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

internal class PresentationSession(
    private val scope: CoroutineScope,
    private val snapshotProvider: suspend () -> PresentationSnapshot?,
    private val nextSnapshotProvider: suspend () -> PresentationSnapshot?,
    private val pageStateProvider: () -> PresentationPageState?,
    private val logger: AppLogger
) {
    data class UiState(
        val presentation: PresentationUiState = PresentationUiState.Idle,
        val accessPending: Boolean = false,
        val startedAtMillis: Long? = null,
        val screenMode: PresentationScreenMode = PresentationScreenMode.CONTENT,
        val laserActive: Boolean = false
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var server: PresentationServer? = null
    private var startJob: Job? = null
    private var accessJob: Job? = null

    fun start() {
        if (server != null || startJob?.isActive == true) return
        _state.update {
            it.copy(
                presentation = PresentationUiState.Starting,
                accessPending = false,
                startedAtMillis = null,
                screenMode = PresentationScreenMode.CONTENT,
                laserActive = false
            )
        }
        startJob = scope.launch {
            val job = coroutineContext.job
            val newServer = PresentationServer(
                snapshotProvider = PresentationSnapshotProvider { snapshotProvider() },
                nextSnapshotProvider = PresentationSnapshotProvider { nextSnapshotProvider() }
            )
            newServer.start()
                .onSuccess { address ->
                    if (!job.isActive) {
                        newServer.stop()
                        return@onSuccess
                    }
                    server = newServer
                    pageStateProvider()?.let(newServer::setPageState)
                    accessJob?.cancel()
                    accessJob = scope.launch {
                        newServer.accessPending.collect { pending ->
                            _state.update { it.copy(accessPending = pending) }
                        }
                    }
                    _state.update {
                        it.copy(
                            presentation = PresentationUiState.Running(address.url),
                            startedAtMillis = System.currentTimeMillis(),
                            screenMode = PresentationScreenMode.CONTENT
                        )
                    }
                }
                .onFailure { error ->
                    newServer.stop()
                    if (job.isActive) {
                        logger.error("Failed to start presentation", error)
                        _state.update { it.copy(presentation = PresentationUiState.Failed) }
                    }
                }
        }
    }

    fun stop() {
        startJob?.cancel()
        startJob = null
        accessJob?.cancel()
        accessJob = null
        server?.stop()
        server = null
        _state.value = UiState()
    }

    fun refreshAddress() {
        if (_state.value.presentation !is PresentationUiState.Running) return
        scope.launch {
            val address = server?.refreshAddress() ?: return@launch
            if (_state.value.presentation is PresentationUiState.Running) {
                _state.update {
                    it.copy(presentation = PresentationUiState.Running(address.url))
                }
            }
        }
    }

    fun respondToAccess(allow: Boolean) {
        if (allow) {
            server?.grantAccess()
            _state.update { it.copy(accessPending = false) }
        } else {
            server?.denyAccess()
            stop()
        }
    }

    fun toggleLaser() {
        if (_state.value.presentation !is PresentationUiState.Running) return
        _state.update { it.copy(laserActive = !it.laserActive) }
    }

    fun deactivateLaser() {
        _state.update { it.copy(laserActive = false) }
    }

    fun setScreenMode(mode: PresentationScreenMode) {
        if (_state.value.presentation !is PresentationUiState.Running) return
        _state.update { it.copy(screenMode = mode) }
        server?.setScreenMode(mode)
    }

    fun updatePageState(state: PresentationPageState) {
        server?.setPageState(state)
    }

    fun notifyContentChanged() {
        server?.notifyContentChanged()
    }

    fun sendLiveInk(event: LiveInkEvent) {
        server?.broadcastLiveInk(event)
    }

    fun sendLaser(x: Float, y: Float, visible: Boolean) {
        server?.broadcastLaser(x, y, visible)
    }

    fun close() {
        stop()
    }
}
