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
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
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

private val ShowcaseVersion = CatalogVersion(value = "showcase")
private const val DELIVERY_SCREEN = "delivery"
private const val COURIER_MAP = "CourierMap"
private const val DELIVERY_STEPS = "DeliverySteps"
private const val ORDER_CARD = "OrderCard"
private const val PREPARING_LABEL = "Preparing"
private const val PICKED_UP_LABEL = "Picked up"
private const val FULL_WAIT_ETA = "14 min"
private const val PICKED_UP_ETA = "11 min"
private const val ETA_SUFFIX = " min"
private const val FIRST_STEP = 1L
private const val COMPONENT_HEIGHT = 40f
private val StageLabelTexts = listOf(PREPARING_LABEL, PICKED_UP_LABEL, "On the way", "Delivered")
private val TickInterval = 1500.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryScreenTest {
    @Test
    fun `given the showcase catalog, when delivery opens, then the order starts with the map, steps and card`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val producer = sampleProducer(waitForTick = { awaitCancellation() })
            [val server, val appEnd] = InMemoryConnection.pair()
            val client = WholeScreenConnection(delegate = appEnd)
            backgroundScope.launch { server.use { producer.serve(connection = it) } }

            client.use {
                client.incoming.test {
                    // Act
                    val first = openDelivery(client = client)

                    // Assert
                    assertEquals(
                        expected = listOf(COURIER_MAP, DELIVERY_STEPS, ORDER_CARD),
                        actual = first.components().map { it.name },
                    )
                    assertTrue(actual = PREPARING_LABEL in first.texts())
                    assertTrue(actual = FULL_WAIT_ETA in first.texts())
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

    @Test
    fun `given the showcase catalog, when delivery opens, then the steps carry the four stage labels in order and the first step`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val producer = sampleProducer(waitForTick = { awaitCancellation() })
            [val server, val appEnd] = InMemoryConnection.pair()
            val client = WholeScreenConnection(delegate = appEnd)
            backgroundScope.launch { server.use { producer.serve(connection = it) } }

            client.use {
                client.incoming.test {
                    // Act
                    val first = openDelivery(client = client)

                    // Assert
                    val steps = first.components().single { it.name == DELIVERY_STEPS }
                    assertEquals(
                        expected = DataValue.ListValue(
                            items = StageLabelTexts.map(DataValue::Text),
                        ),
                        actual = steps.values["labels"],
                    )
                    assertEquals(expected = DataValue.WholeNumber(value = FIRST_STEP), actual = steps.values["step"])
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

    @Test
    fun `given the delivery is open, when the server ticks until the courier picks up, then the screen shows the new status`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
            val startTick = Channel<Unit>()
            val waitingForTick = Channel<Unit>(capacity = Channel.UNLIMITED)
            val producer = sampleProducer(waitForTick = { period ->
                startTick.receive()
                withContext(context = dispatcher) {
                    waitingForTick.send(Unit)
                    delay(period)
                }
            })
            [val server, val appEnd] = InMemoryConnection.pair()
            val client = WholeScreenConnection(delegate = appEnd)
            backgroundScope.launch { server.use { producer.serve(connection = it) } }

            client.use {
                client.incoming.test {
                    var latest = settle(client = client, first = openDelivery(client = client))

                    // Act
                    DeliveryTickSteps.forEach { ticks ->
                        repeat(times = ticks) {
                            startTick.send(Unit)
                            waitingForTick.receive()
                            advanceTimeBy(delayTime = TickInterval)
                            runCurrent()
                        }
                        latest = settle(client = client, first = assertIs<ProducerMessage.Screen>(value = message()))
                    }

                    // Assert
                    assertTrue(actual = PICKED_UP_LABEL in latest.texts())
                    assertEquals(
                        expected = PICKED_UP_ETA,
                        actual = latest.texts().single { it.endsWith(suffix = ETA_SUFFIX) },
                    )
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }
}

private suspend fun ReceiveTurbine<ByteArray>.openDelivery(client: Connection): ProducerMessage.Screen {
    client.send(frame = introductionFrame(catalogVersion = ShowcaseVersion))
    val reply = assertIs<ProducerMessage.Answered>(value = message())
    assertIs<Answer.Accepted>(value = reply.answer)
    client.send(
        frame = codec.encode(message = ConsumerMessage.OpenScreen(screen = DELIVERY_SCREEN, viewport = viewport)),
    )
    return assertIs<ProducerMessage.Screen>(value = message())
}

private suspend fun ReceiveTurbine<ByteArray>.settle(
    client: Connection,
    first: ProducerMessage.Screen,
): ProducerMessage.Screen {
    var screen = first
    while (screen.pending) {
        client.send(frame = codec.encode(message = screen.reportedSizes()))
        client.acknowledge(screen = screen, shown = false)
        screen = assertIs<ProducerMessage.Screen>(value = message())
    }
    client.acknowledge(screen = screen)
    return screen
}

private fun ProducerMessage.Screen.reportedSizes() = ConsumerMessage.ComponentMeasured(
    revision = revision,
    components = components().map { component ->
        Measurement(id = component.id, width = component.maxWidth ?: viewport.width, height = COMPONENT_HEIGHT)
    },
)

private fun ProducerMessage.Screen.texts() = descendants().filterIsInstance<DocumentNode.Text>().map { it.text }
