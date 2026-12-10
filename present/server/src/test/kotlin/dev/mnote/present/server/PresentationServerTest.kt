package dev.mnote.present.server

import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PresentationServerTest {
    private val token = "test-token"
    private val snapshot = PresentationSnapshot(
        bytes = byteArrayOf(1, 2, 3),
        mimeType = "image/webp",
        revision = "page-1"
    )
    private val nextSnapshot = PresentationSnapshot(
        bytes = byteArrayOf(4, 5, 6),
        mimeType = "image/webp",
        revision = "page-2"
    )

    @Test
    fun `refresh address uses the current LAN address`() = runBlocking {
        var host = "192.168.1.20"
        val port = ServerSocket(0).use { it.localPort }
        val server = PresentationServer(
            snapshotProvider = { null },
            port = port,
            addressProvider = LanAddressProvider { host },
            tokenFactory = { "token" }
        )
        try {
            val started = server.start().getOrThrow()
            assertEquals("http://192.168.1.20:$port/s/token/", started.url)

            host = "10.0.0.7"
            val refreshed = server.refreshAddress()

            assertEquals("http://10.0.0.7:$port/s/token/", refreshed?.url)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `viewer is served for the session token`() = testApplication {
        application { presentationModule(token, { snapshot }, emptyEvents()) }

        val response = client.get("/s/$token/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("text", response.contentType()?.contentType)
        assertEquals("html", response.contentType()?.contentSubtype)
        assertTrue(response.bodyAsText().contains("<title>mnote presentation</title>"))
    }

    @Test
    fun `viewer works without a trailing slash`() = testApplication {
        application { presentationModule(token, { snapshot }, emptyEvents()) }

        val response = client.get("/s/$token")

        assertEquals(HttpStatusCode.OK, response.status)
    }

    @Test
    fun `unknown session token is not found`() = testApplication {
        application { presentationModule(token, { snapshot }, emptyEvents()) }

        val response = client.get("/s/wrong-token/")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `snapshot is served as webp`() = testApplication {
        application { presentationModule(token, { snapshot }, emptyEvents()) }

        val response = client.get("/s/$token/snapshot.webp")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.parse("image/webp"), response.contentType())
        assertContentEquals(snapshot.bytes, response.bodyAsBytes())
    }

    @Test
    fun `missing snapshot is not found`() = testApplication {
        application { presentationModule(token, { null }, emptyEvents()) }

        val response = client.get("/s/$token/snapshot.webp")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `next snapshot is served for preloading`() = testApplication {
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                nextSnapshotProvider = { nextSnapshot }
            )
        }

        val response = client.get("/s/$token/next.webp?page=page-2")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.parse("image/webp"), response.contentType())
        assertContentEquals(nextSnapshot.bytes, response.bodyAsBytes())
    }

    @Test
    fun `missing next snapshot is not found`() = testApplication {
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                nextSnapshotProvider = { null }
            )
        }

        val response = client.get("/s/$token/next.webp")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `stale next page request is not found`() = testApplication {
        val pageState = kotlinx.coroutines.flow.MutableStateFlow<PresentationPageState?>(
            PresentationPageState(currentPageId = "page-1", nextPageId = "page-2")
        )
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                sessionState = PresentationSessionState(pageState = pageState),
                nextSnapshotProvider = { nextSnapshot }
            )
        }

        val response = client.get("/s/$token/next.webp?page=page-9")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `next snapshot requires approval`() = testApplication {
        val gate = PresentationAccessGate()
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                accessGate = gate,
                nextSnapshotProvider = { nextSnapshot }
            )
        }

        val blocked = client.get("/s/$token/next.webp")
        assertEquals(HttpStatusCode.Forbidden, blocked.status)

        gate.grant()
        val allowed = client.get("/s/$token/next.webp")
        assertEquals(HttpStatusCode.OK, allowed.status)
    }

    @Test
    fun `root does not expose a session`() = testApplication {
        application { presentationModule(token, { snapshot }, emptyEvents()) }

        val response = client.get("/")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `viewer waits for tablet approval before opening`() = testApplication {
        val gate = PresentationAccessGate()
        application { presentationModule(token, { snapshot }, emptyEvents(), gate) }

        val waiting = client.get("/s/$token/")

        assertEquals(HttpStatusCode.OK, waiting.status)
        assertTrue(waiting.bodyAsText().contains("Waiting for approval"))
        assertTrue(gate.pending.value)

        gate.grant()
        val viewer = client.get("/s/$token/")

        assertEquals(HttpStatusCode.OK, viewer.status)
        assertTrue(viewer.bodyAsText().contains("<title>mnote presentation</title>"))
        assertEquals(false, gate.pending.value)
    }

    @Test
    fun `denied viewer is forbidden`() = testApplication {
        val gate = PresentationAccessGate().apply { deny() }
        application { presentationModule(token, { snapshot }, emptyEvents(), gate) }

        val response = client.get("/s/$token/")

        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertTrue(response.bodyAsText().contains("access denied"))
    }

    @Test
    fun `snapshot requires approval`() = testApplication {
        val gate = PresentationAccessGate()
        application { presentationModule(token, { snapshot }, emptyEvents(), gate) }

        val blocked = client.get("/s/$token/snapshot.webp")
        assertEquals(HttpStatusCode.Forbidden, blocked.status)

        gate.grant()
        val allowed = client.get("/s/$token/snapshot.webp")
        assertEquals(HttpStatusCode.OK, allowed.status)
    }

    @Test
    fun `websocket announces the session and forwards refreshes`() = testApplication {
        val events = MutableSharedFlow<PresentationEvent>()
        application { presentationModule(token, { snapshot }, events) }
        val wsClient = createClient { install(WebSockets) }

        wsClient.webSocket("/s/$token/ws") {
            val hello = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(hello.readText().contains("hello"))

            withTimeout(5.seconds) { events.subscriptionCount.first { it > 0 } }
            events.emit(PresentationEvent.Refresh)

            val refresh = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(refresh.readText().contains("\"type\":\"refresh\""))
        }
    }

    @Test
    fun `websocket announces current and next page ids`() = testApplication {
        val pageState = kotlinx.coroutines.flow.MutableStateFlow<PresentationPageState?>(
            PresentationPageState(currentPageId = "page-1", nextPageId = "page-2")
        )
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                sessionState = PresentationSessionState(pageState = pageState)
            )
        }
        val wsClient = createClient { install(WebSockets) }

        wsClient.webSocket("/s/$token/ws") {
            val hello = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(hello.readText().contains("hello"))

            val page = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            val text = page.readText()
            assertTrue(text.contains("\"type\":\"page\""))
            assertTrue(text.contains("\"currentId\":\"page-1\""))
            assertTrue(text.contains("\"nextId\":\"page-2\""))
        }
    }

    @Test
    fun `websocket restores a black screen on connect`() = testApplication {
        val screen = kotlinx.coroutines.flow.MutableStateFlow(PresentationScreenMode.BLACK)
        application {
            presentationModule(
                token = token,
                snapshotProvider = { snapshot },
                events = emptyEvents(),
                sessionState = PresentationSessionState(screenMode = screen)
            )
        }
        val wsClient = createClient { install(WebSockets) }

        wsClient.webSocket("/s/$token/ws") {
            val hello = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(hello.readText().contains("hello"))

            val screenMessage = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(screenMessage.readText().contains("\"type\":\"screen\""))
            assertTrue(screenMessage.readText().contains("\"mode\":\"black\""))
        }
    }

    @Test
    fun `websocket forwards live ink and laser events`() = testApplication {
        val events = MutableSharedFlow<PresentationEvent>()
        application { presentationModule(token, { snapshot }, events) }
        val wsClient = createClient { install(WebSockets) }

        wsClient.webSocket("/s/$token/ws") {
            val hello = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(hello.readText().contains("hello"))

            withTimeout(5.seconds) { events.subscriptionCount.first { it > 0 } }

            val ink = LiveInkEvent(
                id = "stroke-1",
                phase = LiveInkPhase.START,
                x = 0.25f,
                y = 0.5f,
                color = "#C62828",
                width = 0.002f,
                alpha = 1f
            )
            events.emit(PresentationEvent.Ink(ink))
            val inkMessage = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(inkMessage.readText().contains("\"type\":\"ink\""))
            assertTrue(inkMessage.readText().contains("stroke-1"))

            events.emit(PresentationEvent.Laser(0.4f, 0.6f, true))
            val laserMessage = withTimeout(5.seconds) { incoming.receive() } as Frame.Text
            assertTrue(laserMessage.readText().contains("\"type\":\"laser\""))
            assertTrue(laserMessage.readText().contains("\"visible\":true"))
        }
    }
}

private fun emptyEvents() = MutableSharedFlow<PresentationEvent>()
