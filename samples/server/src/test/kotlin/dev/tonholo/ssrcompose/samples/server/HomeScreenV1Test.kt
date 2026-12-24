@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class HomeScreenV1Test {
    @Test
    fun `given home is open, when measured and then ticked, then it sends three revisions`() = runTest {
        // Arrange
        val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
        val startTick = Channel<Unit>(capacity = 1)
        val waitingForTick = CompletableDeferred<Unit>()
        val producer = Producer {
            catalog(version = "1") {
                screen(name = "home") {
                    HomeScreenV1(waitForTick = { period ->
                        startTick.receive()
                        withContext(context = dispatcher) {
                            waitingForTick.complete(Unit)
                            delay(period)
                        }
                    })
                }
            }
        }
        [val server, val appEnd] = InMemoryConnection.pair()
        val client = WholeScreenConnection(delegate = appEnd)
        backgroundScope.launch { server.use { producer.serve(connection = it) } }

        client.use {
            client.incoming.test {
                client.send(frame = introductionFrame())
                assertEquals(
                    expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = contract)),
                    actual = message(),
                )

                // Act
                val open = ConsumerMessage.OpenScreen(screen = "home", viewport = viewport)
                client.send(frame = codec.encode(message = open))
                val first = assertIs<ProducerMessage.Screen>(value = message())
                client.send(frame = codec.encode(message = first.measurement()))
                client.acknowledge(screen = first, shown = false)
                val settled = assertIs<ProducerMessage.Screen>(value = message())
                client.acknowledge(screen = settled)
                startTick.send(Unit)
                waitingForTick.await()
                advanceTimeBy(delayTime = 3.seconds - 1.milliseconds)
                expectNoEvents()
                advanceTimeBy(delayTime = 1.milliseconds)
                runCurrent()
                val next = assertIs<ProducerMessage.Screen>(value = message())

                // Assert
                assertEquals(
                    expected = setOf("ExpandablePanel", "Ticker"),
                    actual = first.components().map { it.name }.toSet(),
                )
                assertTrue(actual = first.pending)
                assertEquals(expected = 0L, actual = first.count())
                assertFalse(actual = settled.pending)
                assertEquals(expected = 0L, actual = settled.count())
                assertTrue(actual = next.pending)
                assertTrue(actual = next.revision > settled.revision && settled.revision > first.revision)
                assertEquals(expected = 1L, actual = next.count())
            }
        }
    }
}

private fun ProducerMessage.Screen.count() =
    assertIs<DataValue.WholeNumber>(value = components().single { it.name == "Ticker" }.values["count"]).value
