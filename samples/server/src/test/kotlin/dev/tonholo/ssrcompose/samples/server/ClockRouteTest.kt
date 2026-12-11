package dev.tonholo.ssrcompose.samples.server

import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeout

private const val PING = "p"
private val CLOCK_VALUES = listOf(1_700_000_000_001L, 1_700_000_000_002L)
private val TEST_TIMEOUT = 5.seconds

class ClockRouteTest {
    @Test
    fun `given two pings, when answered, then each reply is the server clock at that moment`() = testApplication {
        // Arrange
        val clock = CLOCK_VALUES.iterator()
        application {
            install(WebSockets)
            routing { clockWebSocket(now = clock::next) }
        }

        // Act
        val replies = withTimeout(TEST_TIMEOUT) {
            val replies = mutableListOf<Long>()
            createClient { install(ClientWebSockets) }.webSocket(urlString = CLOCK_PATH) {
                repeat(times = CLOCK_VALUES.size) {
                    outgoing.send(Frame.Text(PING))
                    replies += (incoming.receive() as Frame.Text).readText().toLong()
                }
            }
            replies
        }

        // Assert
        assertEquals(expected = CLOCK_VALUES, actual = replies)
    }
}
