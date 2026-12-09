package dev.mnote.present.server

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A rendered page that the browser viewer can display. */
data class PresentationSnapshot(val bytes: ByteArray, val mimeType: String = "image/webp", val revision: String = "")

fun interface PresentationSnapshotProvider {
    suspend fun snapshot(): PresentationSnapshot?
}

data class PresentationAddress(val url: String, val token: String)

data class PresentationPageState(val currentPageId: String, val nextPageId: String?)

sealed interface PresentationServerState {
    data object Stopped : PresentationServerState
    data object Starting : PresentationServerState
    data class Running(val address: PresentationAddress) : PresentationServerState
    data class Failed(val message: String) : PresentationServerState
}

@Serializable
enum class LiveInkPhase {
    @SerialName("start")
    START,

    @SerialName("move")
    MOVE,

    @SerialName("end")
    END,

    @SerialName("cancel")
    CANCEL
}

/**
 * One point on a live stroke. Coordinates and width are normalised to the
 * page, so the browser can scale them to whatever size the snapshot is shown.
 * [color] is `#RRGGBB`; [alpha] carries highlighter transparency.
 */
@Serializable
data class LiveInkEvent(
    val id: String,
    val phase: LiveInkPhase,
    val x: Float,
    val y: Float,
    val color: String,
    val width: Float,
    val alpha: Float
)

@Serializable
enum class PresentationScreenMode {
    @SerialName("content")
    CONTENT,

    @SerialName("white")
    WHITE,

    @SerialName("black")
    BLACK
}

@Serializable
sealed interface PresentationEvent {
    @Serializable
    @SerialName("refresh")
    data object Refresh : PresentationEvent

    @Serializable
    @SerialName("ink")
    data class Ink(val stroke: LiveInkEvent) : PresentationEvent

    @Serializable
    @SerialName("laser")
    data class Laser(val x: Float, val y: Float, val visible: Boolean) : PresentationEvent

    @Serializable
    @SerialName("screen")
    data class Screen(val mode: PresentationScreenMode) : PresentationEvent

    @Serializable
    @SerialName("page")
    data class Page(val currentId: String, val nextId: String? = null) : PresentationEvent
}
