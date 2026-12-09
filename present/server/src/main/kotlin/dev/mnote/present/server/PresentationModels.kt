package dev.mnote.present.server

/** A rendered page that the browser viewer can display. */
data class PresentationSnapshot(val bytes: ByteArray, val mimeType: String = "image/webp", val revision: String = "")

fun interface PresentationSnapshotProvider {
    suspend fun snapshot(): PresentationSnapshot?
}

data class PresentationAddress(val url: String, val token: String)

sealed interface PresentationServerState {
    data object Stopped : PresentationServerState
    data object Starting : PresentationServerState
    data class Running(val address: PresentationAddress) : PresentationServerState
    data class Failed(val message: String) : PresentationServerState
}
