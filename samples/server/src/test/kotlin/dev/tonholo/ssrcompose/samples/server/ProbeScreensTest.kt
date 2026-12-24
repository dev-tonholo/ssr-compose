@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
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
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.AbstractLongTimeSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource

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
private const val ROW_ON_TOP_AFTER_TICK = "Row 1001 beta"
private val SETTLE_TIMEOUT = 60.seconds
private val TEST_TICK_PERIOD = 100.milliseconds
private const val TICK_CHANNEL_CAPACITY = 1
private const val TIMED_TICKS = 4
private val WORK_AFTER_TICK = 10.milliseconds
private const val RENDERED_TICKS = 3
private val SHORT_WORK_IN_TICK = 5.milliseconds
private val TICK_WINDOW = 400.milliseconds
private const val SCENE_WIDTH = 400
private const val SCENE_HEIGHT = 800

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
    fun `given an open row on top screen, when it ticks, then a new row is first and the others keep their nodes`() =
        runTest {
            val screen = ProbeScreen(shape = ProbeShape.RowOnTop, period = TEST_TICK_PERIOD)
            val tick = Channel<Unit>(capacity = TICK_CHANNEL_CAPACITY)
            withSession(screen = screen, content = { screen.Content(waitForTick = { tick.receive() }) }) { client ->
                // Arrange
                val opened = openAndMeasure(client = client, screen = screen)

                // Act
                tick.send(Unit)
                val ticked = assertIs<ProducerMessage.Screen>(value = message())

                // Assert
                assertEquals(expected = SINGLE_ROW_COUNT, actual = ticked.textCount())
                assertEquals(expected = ROW_ON_TOP_AFTER_TICK, actual = ticked.texts().first().text)
                assertEquals(
                    expected = opened.texts().dropLast(n = 1).map { it.id },
                    actual = ticked.texts().drop(n = 1).map { it.id },
                )
            }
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
    fun `given a 16 ms screen with the default wait, when it renders, then it ticks every 16 ms`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Home, period = 16.milliseconds)

        // Act
        val ticks = renderedTickTimes(screen = screen, work = SHORT_WORK_IN_TICK)

        // Assert
        assertEquals(expected = listOf(16L, 32L, 48L), actual = ticks)
    }

    @Test
    fun `given a 100 ms screen with the default wait, when it renders, then the work delays each tick`() = runTest {
        // Arrange
        val screen = ProbeScreen(shape = ProbeShape.Home, period = TEST_TICK_PERIOD)

        // Act
        val ticks = renderedTickTimes(screen = screen, work = WORK_AFTER_TICK)

        // Assert
        assertEquals(expected = listOf(100L, 210L, 320L), actual = ticks)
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

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.renderedTickTimes(screen: ProbeScreen, work: Duration): List<Long> {
    val consumer = sessionConsumer(screen = screen)
    val clock = WorkingClock(scheduler = testScheduler)
    val ticks = mutableListOf<Long>()
    val tickValue: () -> Long = {
        ticks += clock.elapsedMillis()
        clock.work(duration = work)
        TICK_VALUE
    }
    val scene = ImageComposeScene(
        width = SCENE_WIDTH,
        height = SCENE_HEIGHT,
        coroutineContext = StandardTestDispatcher(scheduler = testScheduler),
    )
    try {
        scene.setContent {
            CompositionLocalProvider(LocalConsumer provides consumer) {
                screen.Content(clock = clock, tickValue = tickValue)
            }
        }
        scene.render()
        testScheduler.advanceTimeBy(delayTime = TICK_WINDOW)
    } finally {
        scene.close()
    }
    return ticks.take(n = RENDERED_TICKS)
}

private suspend fun TestScope.sessionConsumer(screen: ProbeScreen): Consumer {
    var consumer: Consumer? = null
    val content: @Composable () -> Unit = { consumer = LocalConsumer.current }
    withSession(screen = screen, content = content) { client -> openAndMeasure(client = client, screen = screen) }
    return checkNotNull(consumer)
}

/** A test clock that follows [scheduler] and also moves on by the work done between two waits. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
private class WorkingClock(private val scheduler: TestCoroutineScheduler) :
    AbstractLongTimeSource(unit = DurationUnit.MILLISECONDS) {
    private val start = scheduler.currentTime
    private var worked = Duration.ZERO

    fun elapsedMillis(): Long = read()

    fun work(duration: Duration) {
        worked += duration
    }

    override fun read(): Long = scheduler.currentTime - start + worked.inWholeMilliseconds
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
    [val server, val appEnd] = InMemoryConnection.pair()
    val client = WholeScreenConnection(delegate = appEnd)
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
