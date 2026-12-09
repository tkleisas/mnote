package dev.mnote.present.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PresentationAccessState {
    PENDING,
    GRANTED,
    DENIED
}

/**
 * Session-level viewer approval. The first browser request raises [pending];
 * the tablet either grants access for the session or denies it.
 */
class PresentationAccessGate {
    private val _state = MutableStateFlow(PresentationAccessState.PENDING)
    val state: StateFlow<PresentationAccessState> = _state.asStateFlow()

    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    fun requestAccess() {
        if (_state.value == PresentationAccessState.PENDING) {
            _pending.value = true
        }
    }

    fun grant() {
        _state.value = PresentationAccessState.GRANTED
        _pending.value = false
    }

    fun deny() {
        _state.value = PresentationAccessState.DENIED
        _pending.value = false
    }
}
