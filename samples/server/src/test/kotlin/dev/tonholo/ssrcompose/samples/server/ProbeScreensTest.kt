@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import androidx.compose.runtime.Composable
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val ROWS_COMPONENTS = 1_001
private const val ROWS_NODES = 2_003
private const val NODES_COMPONENTS = 100
private const val NODES_NODES = 5_052
private const val ROWS_PANEL_TEXTS = 146
private const val SINGLE_ROW_COUNT = 1_000
private const val SMALL_ROW_COUNT = 100
private const val SCREEN_CONTAINERS = 2
private const val SMALL_ROW_NODES = SMALL_ROW_COUNT + SMALL_ROW_COUNT + SCREEN_CONTAINERS
private const val TICK_VALUE = 1_234L
private const val NEXT_TICK_VALUE = 5_678L
private const val CHANGING_ROW_BEFORE = "Row 1 beta 0000"
private const val CHANGING_ROW_FIRST_UPDATE = "Row 1 beta 1234"
private const val CHANGING_ROW_AFTER = "Row 1 beta 5678"
private val SETTLE_TIMEOUT = 60.seconds
private val TEST_TICK_PERIOD = 100.milliseconds
private const val TICK_CHANNEL_CAPACITY = 1
private const val TIMED_TICKS = 4
private val WORK_AFTER_TICK = 10.milliseconds
private val FIXED_RATE_GAP_LIMIT = 22.milliseconds
private val DELAYED_GAP_MINIMUM = 105.milliseconds
private val TICK_LIMIT = 60.seconds
private val REAL_TIME_TEST_TIMEOUT = 2.minutes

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
    fun `given the single row screen, when it settles, then it holds 1000 rows and no ticker above them`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.SingleRow, period = TEST_TICK_PERIOD)

        // Act
        val settled = settle(screen = screen, waitForTick = { awaitCancellation() })

        // Assert
        assertEquals(expected = SINGLE_ROW_COUNT, actual = settled.componentCount())
        assertEquals(expected = SINGLE_ROW_COUNT, actual = settled.textCount())
    }

    @Test
    fun `given the single row screen, when it opens, then the first row already shows its changing value`() =
        runTest {
            // Arrange
            val screen = ProbeScreen(shape = ProbeShape.SingleRow, period = TEST_TICK_PERIOD)

            // Act
            val settled = settle(screen = screen, waitForTick = { awaitCancellation() })

            // Assert
            assertEquals(expected = CHANGING_ROW_BEFORE, actual = settled.texts().first().text)
        }

    @Test
    fun `given the single row screen, when one update arrives, then only the text of the first row changes`() =
        runTest {
            // Arrange
            val screen = ProbeScreen(shape = ProbeShape.SingleRow, period = TEST_TICK_PERIOD)
            val tick = Channel<Unit>(capacity = TICK_CHANNEL_CAPACITY)
            val tickValues = ArrayDeque(elements = listOf(TICK_VALUE, NEXT_TICK_VALUE))

            // Act
            [val opened, val before, val after] = settleAndUpdate(
                screen = screen,
                waitForTick = { tick.receive() },
                tickValue = { tickValues.removeFirst() },
                update = { tick.send(Unit) },
            )

            // Assert
            assertTrue(actual = before.components().all { it.measured })
            assertEquals(expected = CHANGING_ROW_BEFORE, actual = opened.texts().first().text)
            assertEquals(expected = CHANGING_ROW_FIRST_UPDATE, actual = before.texts().first().text)
            assertEquals(expected = CHANGING_ROW_AFTER, actual = after.texts().first().text)
            assertEquals(
                expected = opened.comparableWithFirstTextBlanked(markMeasured = true),
                actual = before.comparableWithFirstTextBlanked(),
            )
            assertEquals(
                expected = before.comparableWithFirstTextBlanked(),
                actual = after.comparableWithFirstTextBlanked(),
            )
        }

    @Test
    fun `given the small single row screen, when it settles, then it holds 100 components in 202 nodes`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.SingleRowSmall, period = TEST_TICK_PERIOD)

        // Act
        val settled = settle(screen = screen, waitForTick = { awaitCancellation() })

        // Assert
        assertEquals(expected = SMALL_ROW_COUNT, actual = settled.componentCount())
        assertEquals(expected = SMALL_ROW_NODES, actual = settled.nodeCount())
    }

    @Test
    fun `given the small single row screen, when it ticks, then only the text of row 1 changes`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.SingleRowSmall, period = TEST_TICK_PERIOD)
        val tick = Channel<Unit>(capacity = TICK_CHANNEL_CAPACITY)
        val tickValues = ArrayDeque(elements = listOf(TICK_VALUE, NEXT_TICK_VALUE))

        // Act
        [val opened, val before, val after] = settleAndUpdate(
            screen = screen,
            waitForTick = { tick.receive() },
            tickValue = { tickValues.removeFirst() },
            update = { tick.send(Unit) },
        )

        // Assert
        assertEquals(expected = CHANGING_ROW_BEFORE, actual = opened.texts().first().text)
        assertEquals(expected = CHANGING_ROW_FIRST_UPDATE, actual = before.texts().first().text)
        assertEquals(expected = CHANGING_ROW_AFTER, actual = after.texts().first().text)
        assertEquals(
            expected = opened.comparableWithFirstTextBlanked(markMeasured = true),
            actual = before.comparableWithFirstTextBlanked(),
        )
        assertEquals(
            expected = before.comparableWithFirstTextBlanked(),
            actual = after.comparableWithFirstTextBlanked(),
        )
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
    fun `given a 16 ms screen with work after each tick, when it ticks, then it ticks every 16 ms`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Home, period = 16.milliseconds)

        // Act
        val ticks = tickTimes(screen = screen)

        // Assert
        assertEquals(expected = listOf(16L, 32L, 48L, 64L), actual = ticks)
    }

    @Test
    fun `given a 100 ms screen with work after each tick, when it ticks, then the work delays each tick`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Home, period = TEST_TICK_PERIOD)

        // Act
        val ticks = tickTimes(screen = screen)

        // Assert
        assertEquals(expected = listOf(100L, 210L, 320L, 430L), actual = ticks)
    }

    @Test
    fun `given a 16 ms screen with the default wait, when it renders, then two ticks come under 22 ms apart`() =
        runTest(timeout = REAL_TIME_TEST_TIMEOUT) {
            // Arrange
            val screen = ProbeScreen(shape = ProbeShape.Home, period = 16.milliseconds)

            // Act
            val shortGap = measureTickGaps(screen = screen) { gaps -> gaps.first { it < FIXED_RATE_GAP_LIMIT } }

            // Assert
            assertNotNull(actual = shortGap, message = "no two ticks came under $FIXED_RATE_GAP_LIMIT apart")
        }

    @Test
    fun `given a 100 ms screen with the default wait, when it renders, then the work delays each tick`() =
        runTest(timeout = REAL_TIME_TEST_TIMEOUT) {
            // Arrange
            val screen = ProbeScreen(shape = ProbeShape.Home, period = TEST_TICK_PERIOD)

            // Act
            val gaps = measureTickGaps(screen = screen) { gaps -> gaps.take(count = TIMED_TICKS).toList() }

            // Assert
            val measured = assertNotNull(actual = gaps, message = "fewer than $TIMED_TICKS gaps in $TICK_LIMIT")
            assertTrue(actual = measured.all { it >= DELAYED_GAP_MINIMUM }, message = "gaps were $measured")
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

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.tickTimes(screen: ProbeScreen): List<Long> {
    val period = checkNotNull(value = screen.period)
    val waitForTick = screen.waitForTick(clock = testTimeSource)
    return List(size = TIMED_TICKS) {
        waitForTick(period)
        val tickedAt = currentTime
        delay(duration = WORK_AFTER_TICK)
        tickedAt
    }
}

private suspend fun <T> TestScope.measureTickGaps(screen: ProbeScreen, measure: suspend (Flow<Duration>) -> T): T? {
    val ticks = Channel<ComparableTimeMark>(capacity = Channel.UNLIMITED)
    val tickValue: () -> Long = {
        ticks.trySend(element = TimeSource.Monotonic.markNow())
        Thread.sleep(WORK_AFTER_TICK.inWholeMilliseconds)
        TICK_VALUE
    }
    var measured: T? = null
    val content: @Composable () -> Unit = { screen.Content(tickValue = tickValue) }
    withSession(screen = screen, content = content) { client ->
        openAndMeasure(client = client, screen = screen)
        measured = withContext(context = Dispatchers.Default) {
            withTimeoutOrNull(timeout = TICK_LIMIT) { measure(ticks.gaps()) }
        }
    }
    return measured
}

private fun ReceiveChannel<ComparableTimeMark>.gaps(): Flow<Duration> = flow {
    var previous = receive()
    for (mark in this@gaps) {
        emit(value = mark - previous)
        previous = mark
    }
}

private suspend fun TestScope.settleAndUpdate(
    screen: ProbeScreen,
    waitForTick: suspend (Duration) -> Unit,
    tickValue: () -> Long,
    update: suspend () -> Unit,
): Triple<ProducerMessage.Screen, ProducerMessage.Screen, ProducerMessage.Screen> {
    var opened: ProducerMessage.Screen? = null
    var before: ProducerMessage.Screen? = null
    var after: ProducerMessage.Screen? = null
    val content: @Composable () -> Unit = { screen.Content(waitForTick = waitForTick, tickValue = tickValue) }
    withSession(screen = screen, content = content) { client ->
        opened = openAndMeasure(client = client, screen = screen)
        update()
        val measured = assertIs<ProducerMessage.Screen>(value = message())
        client.acknowledge(screen = measured)
        update()
        before = measured
        after = assertIs<ProducerMessage.Screen>(value = message())
    }
    return Triple(checkNotNull(opened), checkNotNull(before), checkNotNull(after))
}

private suspend fun TestScope.settle(
    screen: ProbeScreen,
    waitForTick: suspend (Duration) -> Unit = { },
    tickValue: () -> Long = { 0L },
    updateAfterSettled: (suspend () -> Unit)? = null,
): ProducerMessage.Screen {
    var last: ProducerMessage.Screen? = null
    val content: @Composable () -> Unit = { screen.Content(waitForTick = waitForTick, tickValue = tickValue) }
    withSession(screen = screen, content = content) { client ->
        last = openAndMeasure(client = client, screen = screen)
        if (updateAfterSettled != null) {
            updateAfterSettled()
            last = assertIs<ProducerMessage.Screen>(value = message())
        }
    }
    return checkNotNull(last)
}

private suspend fun TestScope.withSession(
    screen: ProbeScreen,
    content: @Composable () -> Unit,
    block: suspend ReceiveTurbine<ByteArray>.(Connection) -> Unit,
) {
    val producer = Producer {
        catalog(version = "1") {
            screen(name = screen.name) { content() }
        }
    }
    [val server, val client] = InMemoryConnection.pair()
    backgroundScope.launch { server.use { producer.serve(connection = it) } }
    client.use {
        client.incoming.test(timeout = SETTLE_TIMEOUT) {
            block(client)
            cancelAndIgnoreRemainingEvents()
        }
    }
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

private fun ProducerMessage.Screen.texts() = descendants().filterIsInstance<DocumentNode.Text>().toList()

private fun ProducerMessage.Screen.comparableWithFirstTextBlanked(markMeasured: Boolean = false): ScreenDocument {
    val firstTextId = texts().first().id
    return content.copy(root = content.root.comparable(blankedTextId = firstTextId, markMeasured = markMeasured))
}

private fun DocumentNode.Box.comparable(blankedTextId: Int, markMeasured: Boolean): DocumentNode.Box =
    copy(children = children.map { it.comparableNode(blankedTextId = blankedTextId, markMeasured = markMeasured) })

private fun DocumentNode.comparableNode(blankedTextId: Int, markMeasured: Boolean): DocumentNode = when (this) {
    is DocumentNode.Box -> comparable(blankedTextId = blankedTextId, markMeasured = markMeasured)
    is DocumentNode.Scroll -> copy(
        children = children.map { it.comparableNode(blankedTextId = blankedTextId, markMeasured = markMeasured) },
    )
    is DocumentNode.Component -> if (markMeasured) copy(measured = true) else this
    is DocumentNode.Text -> if (id == blankedTextId) copy(text = "") else this
    else -> this
}

private fun ProducerMessage.Screen.textCount() = descendants().count { it is DocumentNode.Text }

private fun ProducerMessage.Screen.componentCount() = components().size

private fun ProducerMessage.Screen.nodeCount() = descendants().count()
