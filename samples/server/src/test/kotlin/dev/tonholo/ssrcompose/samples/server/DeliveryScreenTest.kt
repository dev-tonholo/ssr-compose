@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.samples.server.delivery.ORDER_CYCLE_TICKS
import dev.tonholo.ssrcompose.samples.server.delivery.deliveryAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
private const val SMALL_TIP = "$2"
private const val MIDDLE_TIP = "$3"
private const val LARGE_TIP = "$5"
private const val MIDDLE_TIP_THANKS = "Thanks! $3 tip added for Marta"
private const val LARGE_TIP_THANKS = "Thanks! $5 tip added for Marta"
private const val THANKS_PREFIX = "Thanks!"
private const val SMALL_TIP_UNSELECTED = "$2 tip, not selected"
private const val MIDDLE_TIP_UNSELECTED = "$3 tip, not selected"
private const val LARGE_TIP_UNSELECTED = "$5 tip, not selected"
private const val MIDDLE_TIP_SELECTED = "$3 tip, selected"
private const val LARGE_TIP_SELECTED = "$5 tip, selected"
private const val COURIER_INITIAL = "M"
private val Tips = listOf(SMALL_TIP, MIDDLE_TIP, LARGE_TIP)
private val NoTipSelected = listOf(SMALL_TIP_UNSELECTED, MIDDLE_TIP_UNSELECTED, LARGE_TIP_UNSELECTED)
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
            val ticker = ManualTicker(scope = this)
            withOpenDelivery(waitForTick = ticker::awaitTick) { client, opened ->
                var latest = opened

                // Act
                DeliveryTickSteps.forEach { ticks ->
                    ticker.tick(times = ticks)
                    latest = settle(client = client, first = assertIs<ProducerMessage.Screen>(value = message()))
                }

                // Assert
                assertTrue(actual = PICKED_UP_LABEL in latest.texts())
                assertEquals(
                    expected = PICKED_UP_ETA,
                    actual = latest.texts().single { it.endsWith(suffix = ETA_SUFFIX) },
                )
            }
        }

    @Test
    fun `given the delivery is open, when a tip is tapped, then the server thanks for it and marks that tip only`() =
        runTest(context = StandardTestDispatcher()) {
            withOpenDelivery { client, opened ->
                // Arrange
                assertTrue(actual = opened.texts().none { it.startsWith(prefix = THANKS_PREFIX) })
                assertEquals(expected = NoTipSelected, actual = opened.pillDescriptions())

                // Act
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)

                // Assert
                assertTrue(actual = MIDDLE_TIP_THANKS in tipped.texts())
                assertEquals(
                    expected = listOf(SMALL_TIP_UNSELECTED, MIDDLE_TIP_SELECTED, LARGE_TIP_UNSELECTED),
                    actual = tipped.pillDescriptions(),
                )
                assertEquals(expected = listOf(false, true, false), actual = tipped.pillsInAccentColor())
            }
        }

    @Test
    fun `given a chosen tip, when it is tapped again, then the choice is cleared`() =
        runTest(context = StandardTestDispatcher()) {
            withOpenDelivery { client, opened ->
                // Arrange
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)

                // Act
                val cleared = tap(client = client, screen = tipped, tip = MIDDLE_TIP)

                // Assert
                assertTrue(actual = cleared.texts().none { it.startsWith(prefix = THANKS_PREFIX) })
                assertEquals(expected = NoTipSelected, actual = cleared.pillDescriptions())
                assertEquals(expected = listOf(false, false, false), actual = cleared.pillsInAccentColor())
            }
        }

    @Test
    fun `given a chosen tip, when another tip is tapped, then the choice moves to it`() =
        runTest(context = StandardTestDispatcher()) {
            withOpenDelivery { client, opened ->
                // Arrange
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)

                // Act
                val moved = tap(client = client, screen = tipped, tip = LARGE_TIP)

                // Assert
                assertTrue(actual = LARGE_TIP_THANKS in moved.texts())
                assertTrue(actual = MIDDLE_TIP_THANKS !in moved.texts())
                assertEquals(
                    expected = listOf(SMALL_TIP_UNSELECTED, MIDDLE_TIP_UNSELECTED, LARGE_TIP_SELECTED),
                    actual = moved.pillDescriptions(),
                )
                assertEquals(expected = listOf(false, false, true), actual = moved.pillsInAccentColor())
            }
        }

    @Test
    fun `given a chosen tip, when the same order goes on, then the tip stays chosen`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val ticker = ManualTicker(scope = this)
            withOpenDelivery(waitForTick = ticker::awaitTick) { client, opened ->
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)

                // Act
                val later = runTicks(client = client, ticker = ticker, screen = tipped, count = ORDER_CYCLE_TICKS - 1)

                // Assert
                assertTrue(actual = MIDDLE_TIP_THANKS in later.texts())
                assertEquals(
                    expected = listOf(SMALL_TIP_UNSELECTED, MIDDLE_TIP_SELECTED, LARGE_TIP_UNSELECTED),
                    actual = later.pillDescriptions(),
                )
            }
        }

    @Test
    fun `given a chosen tip, when the next order starts, then no tip is chosen`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val ticker = ManualTicker(scope = this)
            withOpenDelivery(waitForTick = ticker::awaitTick) { client, opened ->
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)

                // Act
                val next = runTicks(client = client, ticker = ticker, screen = tipped, count = ORDER_CYCLE_TICKS)

                // Assert
                assertTrue(actual = PREPARING_LABEL in next.texts())
                assertTrue(actual = FULL_WAIT_ETA in next.texts())
                assertTrue(actual = next.texts().none { it.startsWith(prefix = THANKS_PREFIX) })
                assertEquals(expected = NoTipSelected, actual = next.pillDescriptions())
            }
        }

    @Test
    fun `given the next order started, when a tip is tapped, then the server thanks for it`() =
        runTest(context = StandardTestDispatcher()) {
            // Arrange
            val ticker = ManualTicker(scope = this)
            withOpenDelivery(waitForTick = ticker::awaitTick) { client, opened ->
                val tipped = tap(client = client, screen = opened, tip = MIDDLE_TIP)
                val next = runTicks(client = client, ticker = ticker, screen = tipped, count = ORDER_CYCLE_TICKS)

                // Act
                val again = tap(client = client, screen = next, tip = LARGE_TIP)

                // Assert
                assertTrue(actual = LARGE_TIP_THANKS in again.texts())
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
private class ManualTicker(private val scope: TestScope) {
    private val dispatcher = StandardTestDispatcher(scheduler = scope.testScheduler)
    private val startTick = Channel<Unit>()
    private val waitingForTick = Channel<Unit>(capacity = Channel.UNLIMITED)

    suspend fun awaitTick(period: Duration) {
        startTick.receive()
        withContext(context = dispatcher) {
            waitingForTick.send(Unit)
            delay(period)
        }
    }

    suspend fun tick(times: Int) {
        repeat(times = times) {
            startTick.send(Unit)
            waitingForTick.receive()
            scope.advanceTimeBy(delayTime = TickInterval)
            scope.runCurrent()
        }
    }
}

private suspend fun ReceiveTurbine<ByteArray>.runTicks(
    client: Connection,
    ticker: ManualTicker,
    screen: ProducerMessage.Screen,
    count: Int,
): ProducerMessage.Screen {
    var latest = screen
    (1..count).forEach { tick ->
        ticker.tick(times = 1)
        if (deliveryAt(tick = tick) != deliveryAt(tick = tick - 1)) {
            latest = settle(client = client, first = assertIs<ProducerMessage.Screen>(value = message()))
        }
    }
    return latest
}

private suspend fun TestScope.withOpenDelivery(
    waitForTick: suspend (Duration) -> Unit = { awaitCancellation() },
    test: suspend ReceiveTurbine<ByteArray>.(Connection, ProducerMessage.Screen) -> Unit,
) {
    val producer = sampleProducer(waitForTick = waitForTick)
    [val server, val appEnd] = InMemoryConnection.pair()
    val client = WholeScreenConnection(delegate = appEnd)
    backgroundScope.launch { server.use { producer.serve(connection = it) } }
    client.use {
        client.incoming.test {
            test(client, settle(client = client, first = openDelivery(client = client)))
            cancelAndIgnoreRemainingEvents()
        }
    }
}

private suspend fun ReceiveTurbine<ByteArray>.tap(
    client: Connection,
    screen: ProducerMessage.Screen,
    tip: String,
): ProducerMessage.Screen {
    val click = assertIs<Click.Remote>(value = screen.pill(tip = tip).click)
    client.send(frame = codec.encode(message = ConsumerMessage.Trigger(action = click.action, arguments = emptyList())))
    return settle(client = client, first = assertIs<ProducerMessage.Screen>(value = message()))
}

private fun ProducerMessage.Screen.pill(tip: String) = descendants()
    .filterIsInstance<DocumentNode.Box>()
    .single { box -> box.click != null && box.children.any { it is DocumentNode.Text && it.text == tip } }

private fun ProducerMessage.Screen.pillDescriptions() = Tips.map { pill(tip = it).semantics?.description }

private fun ProducerMessage.Screen.pillsInAccentColor(): List<Boolean> {
    val accent = descendants()
        .filterIsInstance<DocumentNode.Box>()
        .single { box -> box.children.any { it is DocumentNode.Text && it.text == COURIER_INITIAL } }
        .decoration?.background
    return Tips.map { pill(tip = it).decoration?.background == accent }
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
