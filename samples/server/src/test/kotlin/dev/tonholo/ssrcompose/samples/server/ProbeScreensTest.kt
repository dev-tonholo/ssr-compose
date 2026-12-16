@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val ROWS_COMPONENTS = 1_001
private const val ROWS_NODES = 2_003
private const val NODES_COMPONENTS = 100
private const val NODES_NODES = 5_052
private const val ROWS_PANEL_TEXTS = 146
private const val TICK_VALUE = 1_234L
private val SETTLE_TIMEOUT = 60.seconds
private val TEST_TICK_PERIOD = 100.milliseconds
private const val TICK_CHANNEL_CAPACITY = 1

@OptIn(ExperimentalCoroutinesApi::class)
class ProbeScreensTest {
    @Test
    fun `given the rows screen, when it settles, then it holds 1001 components in 2003 nodes`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Rows, period = null)

        // Act
        val settled = settle(screen = screen)

        // Assert
        assertEquals(expected = ROWS_COMPONENTS, actual = settled.componentCount())
        assertEquals(expected = ROWS_NODES, actual = settled.nodeCount())
    }

    @Test
    fun `given the nodes screen, when it settles, then it holds 100 components in 5052 nodes`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Nodes, period = null)

        // Act
        val settled = settle(screen = screen)

        // Assert
        assertEquals(expected = NODES_COMPONENTS, actual = settled.componentCount())
        assertEquals(expected = NODES_NODES, actual = settled.nodeCount())
    }

    @Test
    fun `given the rows panel screen, when it settles, then it holds the field, popup and placement components`() =
        runTest {
            // Arrange
            val screen = ProbeScreen(shape = ProbeShape.RowsPanel, period = null)

            // Act
            val settled = settle(screen = screen)

            // Assert
            assertEquals(
                expected = listOf("FocusField", "PopupButton", "FocusField", "PlacementProbe"),
                actual = settled.components().map { it.name },
            )
            assertEquals(expected = ROWS_PANEL_TEXTS, actual = settled.textCount())
        }

    @Test
    fun `given a screen with no ticks, when it settles, then it never waits for a tick`() = runTest {
        // Arrange
        var waits = 0
        val screen = ProbeScreen(shape = ProbeShape.Rows, period = null)

        // Act
        settle(screen = screen, waitForTick = { waits++ })

        // Assert
        assertEquals(expected = 0, actual = waits)
    }

    @Test
    fun `given a ticking home screen, when a tick passes, then the ticker shows the tick value`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Home, period = TEST_TICK_PERIOD)
        val tick = Channel<Unit>(capacity = TICK_CHANNEL_CAPACITY)

        // Act
        val ticked = settle(
            screen = screen,
            waitForTick = { tick.receive() },
            tickValue = { TICK_VALUE },
            updateAfterSettled = { tick.send(Unit) },
        )

        // Assert
        assertEquals(expected = TICK_VALUE, actual = ticked.firstTicker())
    }

    @Test
    fun `given the probe screens, when listing their names, then every name is unique`() {
        // Arrange
        val names = ProbeScreens.map { it.name }

        // Act
        val unique = names.toSet()

        // Assert
        assertEquals(expected = names.size, actual = unique.size)
    }
}

private suspend fun TestScope.settle(
    screen: ProbeScreen,
    waitForTick: suspend (Duration) -> Unit = { },
    tickValue: () -> Long = { 0L },
    updateAfterSettled: (suspend () -> Unit)? = null,
): ProducerMessage.Screen {
    val producer = Producer {
        catalog(version = "1") {
            screen(name = screen.name) { screen.Content(waitForTick = waitForTick, tickValue = tickValue) }
        }
    }
    [val server, val client] = InMemoryConnection.pair()
    backgroundScope.launch { server.use { producer.serve(connection = it) } }
    var last: ProducerMessage.Screen? = null
    client.use {
        client.incoming.test(timeout = SETTLE_TIMEOUT) {
            last = openAndMeasure(client = client, screen = screen)
            if (updateAfterSettled != null) {
                updateAfterSettled()
                last = assertIs<ProducerMessage.Screen>(value = message())
            }
            cancelAndIgnoreRemainingEvents()
        }
    }
    return checkNotNull(last)
}

private suspend fun ReceiveTurbine<ByteArray>.openAndMeasure(
    client: Connection,
    screen: ProbeScreen,
): ProducerMessage.Screen {
    client.send(frame = introductionFrame())
    message()
    client.send(frame = codec.encode(message = ConsumerMessage.OpenScreen(screen = screen.name, viewport = viewport)))
    val first = assertIs<ProducerMessage.Screen>(value = message())
    client.send(frame = codec.encode(message = first.measurement()))
    client.acknowledge(screen = first)
    return first
}

private fun ProducerMessage.Screen.firstTicker() =
    assertIs<DataValue.WholeNumber>(value = components().first { it.name == "Ticker" }.values["count"]).value

private fun ProducerMessage.Screen.textCount() = descendants().count { it is DocumentNode.Text }

private fun ProducerMessage.Screen.componentCount() = components().size

private fun ProducerMessage.Screen.nodeCount() = descendants().count()
