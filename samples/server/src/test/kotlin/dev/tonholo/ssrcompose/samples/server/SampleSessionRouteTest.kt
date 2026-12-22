package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeout

private val LINK_DELAY = 150.milliseconds
private val TEST_TIMEOUT = 30.seconds

class SampleSessionRouteTest {
    @Test
    fun `given a late network, when the app has an unknown catalog, then it gets the refusal`() = testApplication {
        // Arrange
        val producer = sampleProducer()
        application {
            install(WebSockets)
            routing { sampleSessions(producer = producer, networkDelay = LINK_DELAY) }
        }
        val client = createClient { install(ClientWebSockets) }
        val introduction = introductionFrame(catalogVersion = CatalogVersion(value = "unknown"))
        var reply: ByteArray? = null

        // Act
        withTimeout(TEST_TIMEOUT) {
            client.webSocket(urlString = "/") {
                outgoing.send(Frame.Binary(fin = true, data = introduction))
                reply = (incoming.receive() as Frame.Binary).readBytes()
            }
        }

        // Assert
        val message = codec.decodeProducerMessage(frame = checkNotNull(reply))
        assertIs<Answer.Refused>(value = assertIs<ProducerMessage.Answered>(value = message).answer)
    }
}
