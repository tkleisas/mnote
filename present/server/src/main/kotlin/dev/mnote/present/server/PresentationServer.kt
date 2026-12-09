package dev.mnote.present.server

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.security.SecureRandom
import java.util.Base64
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PresentationServer(
    private val snapshotProvider: PresentationSnapshotProvider,
    private val nextSnapshotProvider: PresentationSnapshotProvider = { null },
    private val port: Int = DEFAULT_PORT,
    private val addressProvider: LanAddressProvider = SystemLanAddressProvider(),
    private val tokenFactory: () -> String = ::newToken
) {
    private val _state = MutableStateFlow<PresentationServerState>(PresentationServerState.Stopped)
    val state: StateFlow<PresentationServerState> = _state.asStateFlow()
    private val accessGate = PresentationAccessGate()
    val accessPending: StateFlow<Boolean> = accessGate.pending
    private val screenMode = MutableStateFlow(PresentationScreenMode.CONTENT)
    private val pageState = MutableStateFlow<PresentationPageState?>(null)

    private val events = MutableSharedFlow<PresentationEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    private val startMutex = Mutex()
    private var engine: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var address: PresentationAddress? = null

    suspend fun start(): Result<PresentationAddress> = startMutex.withLock {
        address?.let { return@withLock Result.success(it) }
        if (engine != null) {
            return@withLock Result.failure(IllegalStateException("Presentation server is already running"))
        }

        _state.value = PresentationServerState.Starting
        val host = addressProvider.localIpv4Address()
        if (host == null) {
            val failure = IllegalStateException("No LAN IPv4 address found")
            _state.value = PresentationServerState.Failed(failure.message.orEmpty())
            return@withLock Result.failure(failure)
        }

        val token = tokenFactory()
        val runningAddress = PresentationAddress(
            url = "http://$host:$port/s/$token/",
            token = token
        )
        screenMode.value = PresentationScreenMode.CONTENT
        pageState.value = null
        val newEngine = embeddedServer(CIO, host = "0.0.0.0", port = port) {
            presentationModule(
                token = token,
                snapshotProvider = snapshotProvider,
                events = events,
                accessGate = accessGate,
                sessionState = PresentationSessionState(screenMode, pageState),
                nextSnapshotProvider = nextSnapshotProvider
            )
        }

        runCatching {
            withContext(Dispatchers.IO) { newEngine.start(wait = false) }
            engine = newEngine
            address = runningAddress
            _state.value = PresentationServerState.Running(runningAddress)
            runningAddress
        }.onFailure { failure ->
            runCatching { newEngine.stop(STOP_GRACE_MILLIS, STOP_TIMEOUT_MILLIS) }
            _state.value = PresentationServerState.Failed(failure.message.orEmpty())
        }
    }

    fun stop() {
        engine?.stop(STOP_GRACE_MILLIS, STOP_TIMEOUT_MILLIS)
        engine = null
        address = null
        pageState.value = null
        _state.value = PresentationServerState.Stopped
    }

    fun grantAccess() {
        accessGate.grant()
    }

    fun denyAccess() {
        accessGate.deny()
    }

    suspend fun refreshAddress(): PresentationAddress? = startMutex.withLock {
        val current = address ?: return@withLock null
        val host = addressProvider.localIpv4Address() ?: return@withLock current
        val refreshed = current.copy(
            url = "http://$host:$port/s/${current.token}/"
        )
        address = refreshed
        _state.value = PresentationServerState.Running(refreshed)
        refreshed
    }

    fun setPageState(state: PresentationPageState) {
        pageState.value = state
        events.tryEmit(PresentationEvent.Page(state.currentPageId, state.nextPageId))
    }

    fun notifyContentChanged() {
        events.tryEmit(PresentationEvent.Refresh)
    }

    fun broadcastLiveInk(event: LiveInkEvent) {
        events.tryEmit(PresentationEvent.Ink(event))
    }

    fun broadcastLaser(x: Float, y: Float, visible: Boolean) {
        events.tryEmit(PresentationEvent.Laser(x, y, visible))
    }

    fun setScreenMode(mode: PresentationScreenMode) {
        screenMode.value = mode
        events.tryEmit(PresentationEvent.Screen(mode))
    }

    companion object {
        const val DEFAULT_PORT: Int = 8080
        private const val STOP_GRACE_MILLIS = 500L
        private const val STOP_TIMEOUT_MILLIS = 1_000L
        private const val EVENT_BUFFER = 256
    }
}

internal data class PresentationSessionState(
    val screenMode: StateFlow<PresentationScreenMode> =
        MutableStateFlow(PresentationScreenMode.CONTENT),
    val pageState: StateFlow<PresentationPageState?> = MutableStateFlow(null)
)

internal fun Application.presentationModule(
    token: String,
    snapshotProvider: PresentationSnapshotProvider,
    events: SharedFlow<PresentationEvent>,
    accessGate: PresentationAccessGate = PresentationAccessGate().apply { grant() },
    sessionState: PresentationSessionState = PresentationSessionState(),
    nextSnapshotProvider: PresentationSnapshotProvider = PresentationSnapshotProvider { null }
) {
    install(WebSockets) {
        pingPeriod = 15.seconds
        timeout = 30.seconds
    }

    routing {
        get("/") {
            call.respondText(
                "Open the presentation address shown on the tablet.",
                status = HttpStatusCode.NotFound
            )
        }

        route("/s/{token}") {
            get { call.respondViewerOrNotFound(token, accessGate) }
            get("/") { call.respondViewerOrNotFound(token, accessGate) }
            get("/snapshot.webp") {
                call.respondSnapshotOrNotFound(token, snapshotProvider, accessGate)
            }
            get("/next.webp") {
                val requestedPage = call.request.queryParameters["page"]
                val expectedPage = sessionState.pageState.value?.nextPageId
                if (requestedPage != null && expectedPage != null && requestedPage != expectedPage) {
                    call.respond(HttpStatusCode.NotFound)
                    return@get
                }
                call.respondSnapshotOrNotFound(token, nextSnapshotProvider, accessGate)
            }

            webSocket("/ws") {
                if (call.parameters["token"] != token ||
                    accessGate.state.value != PresentationAccessState.GRANTED
                ) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Not authorised"))
                    return@webSocket
                }
                servePresentation(events, sessionState.screenMode, sessionState.pageState)
            }
        }
    }
}

private suspend fun ApplicationCall.respondViewerOrNotFound(token: String, accessGate: PresentationAccessGate) {
    if (parameters["token"] != token) {
        respond(HttpStatusCode.NotFound)
        return
    }
    response.header(HttpHeaders.CacheControl, "no-store")
    when (accessGate.state.value) {
        PresentationAccessState.PENDING -> {
            accessGate.requestAccess()
            respondText(PRESENTATION_WAITING_HTML, ContentType.Text.Html)
        }

        PresentationAccessState.GRANTED -> {
            respondText(PRESENTATION_VIEWER_HTML, ContentType.Text.Html)
        }

        PresentationAccessState.DENIED -> {
            respondText(
                PRESENTATION_DENIED_HTML,
                ContentType.Text.Html,
                HttpStatusCode.Forbidden
            )
        }
    }
}

private suspend fun ApplicationCall.respondSnapshotOrNotFound(
    token: String,
    snapshotProvider: PresentationSnapshotProvider,
    accessGate: PresentationAccessGate
) {
    if (parameters["token"] != token) {
        respond(HttpStatusCode.NotFound)
        return
    }
    if (accessGate.state.value != PresentationAccessState.GRANTED) {
        respond(HttpStatusCode.Forbidden)
        return
    }
    val snapshot = snapshotProvider.snapshot()
    if (snapshot == null) {
        respond(HttpStatusCode.NotFound)
    } else {
        response.header(HttpHeaders.CacheControl, "no-store")
        respondBytes(snapshot.bytes, ContentType.parse(snapshot.mimeType))
    }
}

private suspend fun DefaultWebSocketServerSession.servePresentation(
    events: SharedFlow<PresentationEvent>,
    screenMode: StateFlow<PresentationScreenMode>,
    pageState: StateFlow<PresentationPageState?>
) {
    send(Frame.Text("""{"type":"hello"}"""))
    if (screenMode.value != PresentationScreenMode.CONTENT) {
        sendEvent(PresentationEvent.Screen(screenMode.value))
    }
    pageState.value?.let { state ->
        sendEvent(PresentationEvent.Page(state.currentPageId, state.nextPageId))
    }
    val eventSender = launch {
        events.collect { event ->
            send(Frame.Text(PRESENTATION_JSON.encodeToString(PresentationEvent.serializer(), event)))
        }
    }
    try {
        for (frame in incoming) {
            if (frame is Frame.Text && frame.readText() == "ping") {
                send(Frame.Text("""{"type":"pong"}"""))
            }
        }
    } finally {
        eventSender.cancel()
    }
}

private suspend fun DefaultWebSocketServerSession.sendEvent(event: PresentationEvent) {
    send(
        Frame.Text(
            PRESENTATION_JSON.encodeToString(PresentationEvent.serializer(), event)
        )
    )
}

private val PRESENTATION_JSON = Json { classDiscriminator = "type" }

private const val TOKEN_BYTES = 18

private fun newToken(): String {
    val bytes = ByteArray(TOKEN_BYTES)
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
