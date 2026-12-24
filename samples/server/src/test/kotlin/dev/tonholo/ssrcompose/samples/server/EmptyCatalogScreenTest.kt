@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val FixtureVersion = CatalogVersion(value = "empty")
private const val FIXTURE_SCREEN = "server-only"
private const val INITIAL_TEXT = "Server update 0"
private const val UPDATED_TEXT = "Server update 1"
private val UpdateInterval = 3.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class EmptyCatalogScreenTest {
    @Test
    fun `given an empty catalog, when opened, then the document has only server nodes`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val producer = sampleProducer(waitForTick = { awaitCancellation() })
            [val server, val appEnd] = InMemoryConnection.pair()
            val client = WholeScreenConnection(delegate = appEnd)
            backgroundScope.launch { server.use { producer.serve(connection = it) } }

            client.use {
                client.incoming.test {
                    // Act
                    val first = openFixture(client = client)

                    // Assert
                    assertTrue(actual = INITIAL_TEXT in first.texts())
                    assertTrue(actual = first.components().isEmpty())
                    assertTrue(actual = first.descendants().filterIsInstance<DocumentNode.Box>().any { box ->
                        box.decoration?.let { it.background != null && it.border != null } == true
                    })
                    val scroll = first.descendants().filterIsInstance<DocumentNode.Scroll>().single()
                    assertEquals(
                        expected = DocumentNode.Scroll.Orientation.Vertical,
                        actual = scroll.orientation,
                    )
                    assertTrue(actual = scroll.contentHeight > viewport.height)
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

    @Test
    fun `given the screen is open, when the server ticks, then a new revision has the new text`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
            val startTick = Channel<Unit>()
            val waitingForTick = CompletableDeferred<Unit>()
            val producer = sampleProducer(waitForTick = { period ->
                startTick.receive()
                withContext(context = dispatcher) {
                    waitingForTick.complete(Unit)
                    delay(period)
                }
            })
            [val server, val appEnd] = InMemoryConnection.pair()
            val client = WholeScreenConnection(delegate = appEnd)
            backgroundScope.launch { server.use { producer.serve(connection = it) } }

            client.use {
                client.incoming.test {
                    val first = openFixture(client = client)
                    client.acknowledge(screen = first)

                    // Act
                    startTick.send(Unit)
                    waitingForTick.await()
                    advanceTimeBy(delayTime = UpdateInterval)
                    runCurrent()
                    val next = assertIs<ProducerMessage.Screen>(value = message())

                    // Assert
                    assertTrue(actual = next.revision > first.revision)
                    assertTrue(actual = UPDATED_TEXT in next.texts())
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }
}

private suspend fun ReceiveTurbine<ByteArray>.openFixture(client: Connection): ProducerMessage.Screen {
    client.send(frame = introductionFrame(catalogVersion = FixtureVersion))
    val reply = assertIs<ProducerMessage.Answered>(value = message())
    assertIs<Answer.Accepted>(value = reply.answer)
    client.send(frame = codec.encode(message = ConsumerMessage.OpenScreen(screen = FIXTURE_SCREEN, viewport = viewport)))
    return assertIs<ProducerMessage.Screen>(value = message())
}

private fun ProducerMessage.Screen.texts() = descendants().filterIsInstance<DocumentNode.Text>().map { it.text }
