package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val REPLACEMENT = "replacement"
private const val CARD = "Card"
private const val MOVED_COUNT = 5
private const val CARD_HEIGHT_DP = 40f
private const val LATER_HEIGHT_DP = 60f
private const val FINAL_HEIGHT_DP = 80f
private const val FIXED_WIDTH_DP = 200f
private const val FIXED_HEIGHT_DP = 100f
private const val LARGEST_SIDE_DP = 100_000f
private const val DENSE_DEVICE = 4f
private val RESIZED = Viewport(width = 300f, height = 500f)
private val MIDDLE = Viewport(width = 320f, height = 520f)
private val LATEST = Viewport(width = 340f, height = 540f)
private val WINDOW = 1.seconds
private val TICK = 1.milliseconds
private val ONE_MESSAGE_PER_WINDOW = ProducerLimits(measurementsPerSecond = 1)

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionViewportTest {
    @Test
    fun `given a screen with moved state, when the viewport changes, then it is resized with its state`() = runTest {
        // Arrange
        lateinit var counter: MutableIntState
        val producer = viewportProducer(
            HOME to {
                val count = remember { mutableIntStateOf(value = 0) }.also { counter = it }
                ShownText(text = "${count.intValue}")
            },
        )
        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)
            client.acknowledge(screen = first)
            counter.intValue = MOVED_COUNT
            val moved = client.awaitScreen()
            client.acknowledge(screen = moved)

            // Act
            client.resize(viewport = RESIZED)
            val resized = client.awaitScreen()

            // Assert
            assertTrue(actual = resized.revision > moved.revision)
            assertEquals(expected = RESIZED, actual = resized.rootSize())
            assertEquals(expected = "$MOVED_COUNT", actual = resized.text())
        }
    }

    @Test
    fun `given a waiting request, when the viewport changes, then only the request takes the new size`() = runTest {
        // Arrange
        val laidOut = mutableListOf<Int>()
        val producer = viewportProducer(
            HOME to { Box(modifier = Modifier.fillMaxSize().onSizeChanged { laidOut.add(it.width) }) },
            REPLACEMENT to {},
        )
        val release = CompletableDeferred<Unit>()
        val blockedScreen = CompletableDeferred<ProducerMessage.Screen>()
        withClient(
            producer = producer,
            wrapServer = { server ->
                FakeConnection(
                    delegate = server,
                    sending = CompletableDeferred(),
                    releaseFirstScreen = release,
                    blockedScreen = blockedScreen,
                )
            },
        ) { client ->
            client.request(screen = HOME)
            client.acknowledge(screen = blockedScreen.awaitCompleted())
            client.request(screen = REPLACEMENT)
            runCurrent()
            val laidOutBefore = laidOut.toList()

            // Act
            client.resize(viewport = RESIZED)
            advanceUntilIdle()
            release.complete(Unit)
            val closed = client.awaitScreen()
            val replacement = client.awaitScreen()

            // Assert
            assertEquals(expected = laidOutBefore, actual = laidOut)
            assertEquals(expected = VIEWPORT, actual = closed.rootSize())
            assertEquals(expected = REPLACEMENT, actual = replacement.screen)
            assertEquals(expected = RESIZED, actual = replacement.rootSize())
        }
    }

    @Test
    fun `given no open screen, when the viewport changes, then the next screen has its own space`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {})
        withClient(producer = producer) { client ->
            // Act
            client.resize(viewport = RESIZED)
            advanceUntilIdle()
            client.expectNoReply()
            val opened = client.open(screen = HOME)

            // Assert
            assertEquals(expected = VIEWPORT, actual = opened.rootSize())
        }
    }

    @Test
    fun `given a viewport with no screen, when the next screen is resized, then it need not wait`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {}, limits = ONE_MESSAGE_PER_WINDOW)
        withClient(producer = producer) { client ->
            client.resize(viewport = MIDDLE)
            client.acknowledge(screen = client.open(screen = HOME))
            val windowEnd = currentTime + WINDOW.inWholeMilliseconds

            // Act
            client.resize(viewport = RESIZED)
            val resized = client.awaitScreen()

            // Assert
            assertTrue(actual = currentTime < windowEnd)
            assertEquals(expected = RESIZED, actual = resized.rootSize())
        }
    }

    @Test
    fun `given the limit is reached, when the viewport changes twice, then the last applies next window`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {}, limits = ONE_MESSAGE_PER_WINDOW)
        withClient(producer = producer) { client ->
            client.acknowledge(screen = client.open(screen = HOME))
            val windowEnd = currentTime + WINDOW.inWholeMilliseconds
            client.resize(viewport = RESIZED)
            client.acknowledge(screen = client.awaitScreen())

            // Act
            client.resize(viewport = MIDDLE)
            client.resize(viewport = LATEST)
            runCurrent()
            advanceTimeBy(delayTimeMillis = windowEnd - currentTime - TICK.inWholeMilliseconds)
            client.expectNoReply()
            advanceTimeBy(delayTime = TICK)
            val updated = client.awaitScreen()

            // Assert
            assertEquals(expected = windowEnd, actual = currentTime)
            assertEquals(expected = LATEST, actual = updated.rootSize())
        }
    }

    @Test
    fun `given a held viewport, when a screen is opened, then the held one is dropped`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {}, limits = ONE_MESSAGE_PER_WINDOW)
        withClient(producer = producer) { client ->
            client.acknowledge(screen = client.open(screen = HOME))
            client.resize(viewport = RESIZED)
            client.acknowledge(screen = client.awaitScreen())
            client.resize(viewport = LATEST)
            runCurrent()

            // Act
            val reopened = client.open(screen = HOME)
            client.acknowledge(screen = reopened)
            advanceTimeBy(delayTime = WINDOW)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = VIEWPORT, actual = reopened.rootSize())
            client.expectNoReply()
        }
    }

    @Test
    fun `given a frame out, when the viewport changes twice, then one frame follows the confirm`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {})
        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)

            // Act
            client.resize(viewport = RESIZED)
            advanceUntilIdle()
            client.resize(viewport = LATEST)
            advanceUntilIdle()
            client.expectNoReply()
            client.acknowledge(screen = first)
            val next = client.awaitScreen()
            client.acknowledge(screen = next)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = LATEST, actual = next.rootSize())
            client.expectNoReply()
        }
    }

    @Test
    fun `given a confirmed screen, when the same viewport arrives, then no frame is sent`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to { ShownText(text = HOME) })
        withClient(producer = producer) { client ->
            client.acknowledge(screen = client.open(screen = HOME))

            // Act
            client.resize(viewport = VIEWPORT)
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
        }
    }

    @Test
    fun `given a component that fills the width, when the viewport changes, then it is measured again`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            client.report(screen = client.open(screen = HOME), width = VIEWPORT.width, height = CARD_HEIGHT_DP)
            val settled = client.awaitScreen()
            client.acknowledge(screen = settled)

            // Act
            client.resize(viewport = RESIZED)
            val resized = client.awaitScreen()
            client.report(screen = resized, width = RESIZED.width, height = LATER_HEIGHT_DP)
            val measured = client.awaitScreen()

            // Assert
            assertTrue(actual = resized.pending)
            assertFalse(actual = measured.pending)
            assertEquals(expected = RESIZED.width, actual = measured.card().width)
            assertEquals(expected = LATER_HEIGHT_DP, actual = measured.card().height)
        }
    }

    @Test
    fun `given a component in a fixed box, when the viewport changes, then it keeps its size`() = runTest {
        // Arrange
        val producer = viewportProducer(
            HOME to {
                Box(modifier = Modifier.size(width = FIXED_WIDTH_DP.dp, height = FIXED_HEIGHT_DP.dp)) {
                    ConsumerComponent(catalogVersion = CATALOG, name = CARD)
                }
            },
        )
        withClient(producer = producer) { client ->
            client.report(screen = client.open(screen = HOME), width = FIXED_WIDTH_DP, height = CARD_HEIGHT_DP)
            val settled = client.awaitScreen()
            client.acknowledge(screen = settled)

            // Act
            client.resize(viewport = RESIZED)
            val resized = client.awaitScreen()

            // Assert
            assertEquals(expected = RESIZED, actual = resized.rootSize())
            assertFalse(actual = resized.pending)
            assertEquals(expected = FIXED_WIDTH_DP, actual = resized.card().width)
            assertEquals(expected = CARD_HEIGHT_DP, actual = resized.card().height)
        }
    }

    @Test
    fun `given a report before the confirm, when the viewport changed first, then the new size is asked`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            client.report(screen = client.open(screen = HOME), width = VIEWPORT.width, height = CARD_HEIGHT_DP)
            val settled = client.awaitScreen()

            // Act
            client.resize(viewport = RESIZED)
            client.report(screen = settled, width = VIEWPORT.width, height = LATER_HEIGHT_DP)
            val resized = client.awaitScreen()
            client.report(screen = resized, width = RESIZED.width, height = FINAL_HEIGHT_DP)
            val measured = client.awaitScreen()

            // Assert
            assertTrue(actual = resized.pending)
            assertEquals(expected = RESIZED.width, actual = resized.card().width)
            assertEquals(expected = LATER_HEIGHT_DP, actual = resized.card().height)
            assertFalse(actual = measured.pending)
            assertEquals(expected = RESIZED.width, actual = measured.card().width)
            assertEquals(expected = FINAL_HEIGHT_DP, actual = measured.card().height)
        }
    }

    @Test
    fun `given a resized frame, when a report for the old size arrives, then it is not used`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            client.report(screen = client.open(screen = HOME), width = VIEWPORT.width, height = CARD_HEIGHT_DP)
            val settled = client.awaitScreen()
            client.acknowledge(screen = settled)
            client.resize(viewport = RESIZED)
            val resized = client.awaitScreen()

            // Act
            client.send(message = settled.measurement(width = VIEWPORT.width, height = LATER_HEIGHT_DP))
            client.acknowledge(screen = resized)
            advanceUntilIdle()
            client.expectNoReply()
            client.report(screen = resized, width = RESIZED.width, height = FINAL_HEIGHT_DP)
            val measured = client.awaitScreen()

            // Assert
            assertFalse(actual = measured.pending)
            assertEquals(expected = RESIZED.width, actual = measured.card().width)
            assertEquals(expected = FINAL_HEIGHT_DP, actual = measured.card().height)
        }
    }

    @Test
    fun `given a new viewport, when the screen is asked again, then it has the space of the request`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {})
        withClient(producer = producer) { client ->
            client.open(screen = HOME)

            // Act
            client.resize(viewport = RESIZED)
            val reopened = client.open(screen = HOME)
            client.acknowledge(screen = reopened)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = VIEWPORT, actual = reopened.rootSize())
            client.expectNoReply()
        }
    }

    @Test
    fun `given a screen asked again, when the viewport changes, then the new screen takes it`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {})
        withClient(producer = producer) { client ->
            client.open(screen = HOME)

            // Act
            client.request(screen = HOME)
            client.resize(viewport = RESIZED)
            val reopened = client.awaitScreen()

            // Assert
            assertEquals(expected = RESIZED, actual = reopened.rootSize())
        }
    }

    @Test
    fun `given a dense device, when a side of 100,000 dp arrives, then the screen stops as on open`() = runTest {
        // Arrange
        val producer = viewportProducer(HOME to {}, REPLACEMENT to {})
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(
                producer = producer,
                introduction = screenIntroduction().copy(device = testDevice(density = DENSE_DEVICE)),
            ) { client ->
                client.acknowledge(screen = client.open(screen = HOME))

                // Act
                client.resize(viewport = Viewport(width = LARGEST_SIDE_DP, height = VIEWPORT.height))
                val reply = client.awaitReply()
                val failure = events.awaitItem()
                val replacement = client.open(screen = REPLACEMENT)

                // Assert
                assertEquals(expected = HOME, actual = assertIs<ProducerMessage.ScreenUnavailable>(reply).screen)
                assertEquals(expected = HOME, actual = assertIs<ProducerEvent.ScreenStopped>(failure).screen)
                assertEquals(expected = REPLACEMENT, actual = replacement.screen)
            }
            events.cancel()
        }
    }
}

private fun TestScope.viewportProducer(
    vararg screens: Pair<String, @Composable () -> Unit>,
    limits: ProducerLimits = ProducerLimits(),
) = screenProducer(screens = screens, limits = limits, environment = screenEnvironment(virtualScene = true))

private suspend fun ScreenClient.resize(viewport: Viewport) =
    send(message = ConsumerMessage.ViewportChanged(viewport = viewport))

private suspend fun ScreenClient.acknowledge(screen: ProducerMessage.Screen) =
    send(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = false))

private suspend fun ScreenClient.report(screen: ProducerMessage.Screen, width: Float, height: Float) {
    send(message = screen.measurement(width = width, height = height))
    acknowledge(screen = screen)
}

private fun ProducerMessage.Screen.measurement(width: Float, height: Float) = ConsumerMessage.ComponentMeasured(
    revision = revision,
    components = listOf(Measurement(id = card().id, width = width, height = height, slots = emptyMap())),
)

private fun ProducerMessage.Screen.card(): DocumentNode.Component {
    val remaining = ArrayDeque<DocumentNode>(listOf(content.root))
    while (remaining.isNotEmpty()) {
        when (val node = remaining.removeFirst()) {
            is DocumentNode.Component -> return node
            is DocumentNode.Box -> remaining.addAll(node.children)
            else -> Unit
        }
    }
    error("The screen has no app component")
}

private fun ProducerMessage.Screen.rootSize() = Viewport(width = content.root.width, height = content.root.height)

private fun ProducerMessage.Screen.text(): String =
    assertIs<DocumentNode.Text>(value = content.root.children.single()).text
