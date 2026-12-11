@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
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

private val codec = MessageCodec.json()
private val contract = ContractVersion(value = 1)
private val viewport = Viewport(width = 400f, height = 800f)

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
        val (server, client) = InMemoryConnection.pair()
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
                client.acknowledge(screen = first)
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

private suspend fun ReceiveTurbine<ByteArray>.message() = codec.decodeProducerMessage(frame = awaitItem())

private suspend fun Connection.acknowledge(screen: ProducerMessage.Screen) =
    send(frame = codec.encode(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true)))

private fun ProducerMessage.Screen.components() = content.root.children.filterIsInstance<DocumentNode.Component>()

private fun ProducerMessage.Screen.count() =
    assertIs<DataValue.WholeNumber>(value = components().single { it.name == "Ticker" }.values["count"]).value

private fun ProducerMessage.Screen.measurement() = ConsumerMessage.ComponentMeasured(
    revision = revision,
    components = components().map { component ->
        Measurement(id = component.id, width = component.width, height = component.height)
    },
)

private fun introductionFrame() = codec.encodeFirstFrame(
    introduce = ConsumerMessage.Introduce(
        introduction = Introduction(
            contractVersion = contract,
            catalogVersion = CatalogVersion(value = "1"),
            app = AppIdentity(version = "1.0.0", variant = "test"),
            device = testDevice(),
        ),
    ),
)

private fun testDevice() = DeviceContext(
    density = 1f,
    screenWidthPx = viewport.width.toInt(),
    screenHeightPx = viewport.height.toInt(),
    theme = Theme.Light,
    language = "en-US",
    fontScale = 1f,
    fontScaleCurve = FontScaleCurve(
        points = FontScaleCurve.SAMPLED_SIZES.map { size -> FontScalePoint(sp = size, dp = size) },
    ),
    layoutDirection = LayoutDirection.Ltr,
)
