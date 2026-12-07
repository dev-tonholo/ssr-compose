package dev.tonholo.ssrcompose.samples.server

import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

private const val SOCKET_PATH = "/test"
private val TEST_TIMEOUT = 5.seconds

class WebSocketConnectionTest {
    @Test
    fun `given two binary frames, when received, then they arrive in order`() = testApplication {
        // Arrange
        val first = byteArrayOf(1)
        val second = byteArrayOf(2)
        installRoute { connection ->
            connection.incoming.take(count = 2).collect { connection.send(frame = it) }
        }

        // Act
        val replies = withTimeout(TEST_TIMEOUT) {
            createClient { install(ClientWebSockets) }.let { socketClient ->
                val frames = mutableListOf<ByteArray>()
                socketClient.webSocket(urlString = SOCKET_PATH) {
                    outgoing.send(Frame.Binary(fin = true, data = first))
                    outgoing.send(Frame.Binary(fin = true, data = second))
                    repeat(times = 2) { frames += (incoming.receive() as Frame.Binary).readBytes() }
                }
                frames
            }
        }

        // Assert
        assertContentEquals(expected = first, actual = replies.first())
        assertContentEquals(expected = second, actual = replies.last())
    }

    @Test
    fun `given an open socket, when the peer closes, then incoming completes`() = testApplication {
        // Arrange
        val received = CompletableDeferred<List<ByteArray>>()
        installRoute { connection -> received.complete(connection.incoming.toList()) }

        // Act
        val frames = withTimeout(TEST_TIMEOUT) {
            createClient { install(ClientWebSockets) }.webSocket(urlString = SOCKET_PATH) { close() }
            received.await()
        }

        // Assert
        assertTrue(actual = frames.isEmpty())
    }
}

private fun ApplicationTestBuilder.installRoute(handle: suspend (WebSocketConnection) -> Unit) {
    application {
        install(WebSockets)
        routing {
            webSocket(path = SOCKET_PATH) {
                WebSocketConnection(session = this).use { handle(it) }
            }
        }
    }
}
