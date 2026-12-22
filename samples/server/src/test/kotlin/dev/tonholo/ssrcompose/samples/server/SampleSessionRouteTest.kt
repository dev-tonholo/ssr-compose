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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeout

private val LINK_DELAY = 150.milliseconds
private val TEST_TIMEOUT = 30.seconds
private const val STAMPS_WITH_LATE_MESSAGE = 3

class SampleSessionRouteTest {
    @Test
    fun `given a late network, when the app has an unknown catalog, then it gets the refusal`() = testApplication {
        // Arrange
        val producer = sampleProducer()
        val clock = TestTimeSource()
        val time = NetworkTime(clock = clock, wait = { clock += it })
        application {
            install(WebSockets)
            routing { sampleSessions(networkDelay = LINK_DELAY, time = time, serve = producer::serveSampleConnection) }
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

    @Test
    fun `given a late network, when a message is answered, then each direction adds one delay`() = testApplication {
        // Arrange
        val clock = TestTimeSource()
        val start = clock.markNow()
        val time = NetworkTime(clock = clock, wait = { clock += it })
        var messageArrived = Duration.ZERO
        var answerArrived = Duration.ZERO
        application {
            install(WebSockets)
            routing {
                sampleSessions(networkDelay = LINK_DELAY, time = time) { connection ->
                    val message = connection.incoming.first()
                    messageArrived = start.elapsedNow()
                    connection.send(frame = message)
                }
            }
        }
        val client = createClient { install(ClientWebSockets) }

        // Act
        withTimeout(TEST_TIMEOUT) {
            client.webSocket(urlString = "/") {
                outgoing.send(Frame.Binary(fin = true, data = byteArrayOf(1)))
                incoming.receive()
                answerArrived = start.elapsedNow()
            }
        }

        // Assert
        assertEquals(expected = listOf(LINK_DELAY, LINK_DELAY * 2), actual = listOf(messageArrived, answerArrived))
    }

    @Test
    fun `given an answer on its way, when the session ended and the app still sends, then the answer arrives`() =
        testApplication {
            // Arrange
            val clock = FakeCountingClock()
            val answered = CompletableDeferred<Unit>()
            val closing = CompletableDeferred<Unit>()
            val mayGoOut = CompletableDeferred<Unit>()
            val time = NetworkTime(clock = clock, wait = { if (answered.isCompleted) mayGoOut.await() })
            application {
                install(WebSockets)
                routing {
                    sampleSessions(networkDelay = LINK_DELAY, time = time) { connection ->
                        connection.incoming.first()
                        answered.complete(value = Unit)
                        connection.send(frame = byteArrayOf(2))
                        connection.close()
                        closing.complete(value = Unit)
                    }
                }
            }
            val client = createClient { install(ClientWebSockets) }
            var answer: Frame? = null

            // Act
            withTimeout(TEST_TIMEOUT) {
                client.webSocket(urlString = "/") {
                    outgoing.send(Frame.Binary(fin = true, data = byteArrayOf(1)))
                    closing.await()
                    outgoing.send(Frame.Binary(fin = true, data = byteArrayOf(3)))
                    select {
                        async { clock.marks.first { it == STAMPS_WITH_LATE_MESSAGE } }.onAwait { }
                        closeReason.onAwait { }
                    }
                    mayGoOut.complete(value = Unit)
                    answer = incoming.receiveCatching().getOrNull()
                    coroutineContext.cancelChildren()
                }
            }

            // Assert
            assertContentEquals(expected = byteArrayOf(2), actual = answer?.readBytes())
        }
}

private class FakeCountingClock : TimeSource.WithComparableMarks {
    private val clock = TestTimeSource()
    val marks = MutableStateFlow(value = 0)

    override fun markNow(): ComparableTimeMark = clock.markNow().also { marks.update { it + 1 } }
}
