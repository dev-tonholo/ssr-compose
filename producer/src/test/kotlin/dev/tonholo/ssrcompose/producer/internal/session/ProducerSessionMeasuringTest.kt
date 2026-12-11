package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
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

private const val HOME = "home"
private const val REPLACEMENT = "replacement"
private const val CARD = "Card"
private const val FOOTER = "Footer"
private const val CONTENT = "content"
private const val WIDTH_DP = 120f
private const val FIRST_HEIGHT_DP = 40f
private const val LATER_HEIGHT_DP = 60f
private const val FUTURE_HEIGHT_DP = 80f
private const val SLOT_WIDTH_DP = 100f
private const val UNKNOWN_ID = -1
private const val OVERSIZED_HEIGHT_DP = 90_000f
private const val FUTURE_REVISION_OFFSET = 100L
private val WINDOW = 1.seconds
private val TICK = 1.milliseconds
private val EARLY_IN_WINDOW = 500.milliseconds
private val ONE_REPORT_PER_WINDOW = ProducerLimits(measurementsPerSecond = 1)

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionMeasuringTest {
    @Test
    fun `given an unmeasured component, when its report arrives, then the sent screen is ready`() = runTest {
        // Arrange
        val producer = measuringProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        withClient(producer = producer) { client ->
            val pending = client.open(screen = HOME)

            // Act
            client.report(screen = pending, height = FIRST_HEIGHT_DP)
            val settled = client.awaitScreen()
            val timeAfterReport = currentTime
            advanceUntilIdle()

            // Assert
            assertTrue(actual = pending.pending)
            assertFalse(actual = settled.pending)
            assertTrue(actual = settled.revision > pending.revision)
            assertEquals(expected = WIDTH_DP, actual = settled.component().width)
            assertEquals(expected = FIRST_HEIGHT_DP, actual = settled.component().height)
            assertTrue(actual = currentTime - timeAfterReport < EARLY_IN_WINDOW.inWholeMilliseconds)
        }
    }

    @Test
    fun `given a held report, when a future report names its component, then the held size still applies`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) },
            limits = ONE_REPORT_PER_WINDOW,
        )
        withClient(producer = producer) { client ->
            val pending = client.open(screen = HOME)
            client.report(screen = pending, height = FIRST_HEIGHT_DP)
            val settled = client.awaitScreen()

            // Act
            client.report(screen = settled, height = LATER_HEIGHT_DP)
            client.send(message = settled.measurement(height = FUTURE_HEIGHT_DP).copy(revision = settled.revision + 1))
            runCurrent()
            advanceTimeBy(delayTime = WINDOW)
            val updated = client.awaitScreen()

            // Assert
            assertEquals(expected = LATER_HEIGHT_DP, actual = updated.component().height)
        }
    }

    @Test
    fun `given the rate limit is reached, when the window ends without input, then the held size applies`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) },
            limits = ONE_REPORT_PER_WINDOW,
        )
        withClient(producer = producer) { client ->
            val pending = client.open(screen = HOME)
            val windowEnd = currentTime + WINDOW.inWholeMilliseconds
            client.report(screen = pending, height = FIRST_HEIGHT_DP)
            val settled = client.awaitScreen()

            // Act
            client.report(screen = settled, height = LATER_HEIGHT_DP)
            runCurrent()
            advanceTimeBy(delayTimeMillis = windowEnd - currentTime - TICK.inWholeMilliseconds)
            client.expectNoReply()
            advanceTimeBy(delayTime = TICK)
            val updated = client.awaitScreen()

            // Assert
            assertEquals(expected = windowEnd, actual = currentTime)
            assertFalse(actual = updated.pending)
            assertEquals(expected = LATER_HEIGHT_DP, actual = updated.component().height)
        }
    }

    @Test
    fun `given a held report for a departed component, when the window ends, then fresh reports pass`() = runTest {
        // Arrange
        val showFooter = mutableStateOf(value = true)
        val producer = measuringProducer(
            HOME to {
                ConsumerComponent(catalogVersion = CATALOG, name = CARD)
                if (showFooter.value) ConsumerComponent(catalogVersion = CATALOG, name = FOOTER)
            },
            limits = ONE_REPORT_PER_WINDOW,
        )
        withClient(producer = producer) { client ->
            val pending = client.open(screen = HOME)
            client.send(
                message = pending.measurement(height = FIRST_HEIGHT_DP).copy(
                    components = listOf(
                        pending.component().size(height = FIRST_HEIGHT_DP),
                        pending.component(name = FOOTER).size(height = FIRST_HEIGHT_DP),
                    ),
                ),
            )
            client.acknowledge(screen = pending)
            val settled = client.awaitScreen()
            client.send(message = settled.measurement(height = LATER_HEIGHT_DP, name = FOOTER))
            client.acknowledge(screen = settled)
            runCurrent()

            // Act
            showFooter.value = false
            val withoutFooter = client.awaitScreen()
            advanceTimeBy(delayTime = WINDOW)
            val newWindow = currentTime
            client.report(screen = withoutFooter, height = LATER_HEIGHT_DP)
            val updated = client.awaitScreen()

            // Assert
            assertEquals(expected = 1, actual = updated.content.root.children.size)
            assertEquals(expected = LATER_HEIGHT_DP, actual = updated.component().height)
            assertTrue(actual = currentTime - newWindow < EARLY_IN_WINDOW.inWholeMilliseconds)
        }
    }

    @Test
    fun `given a held report, when a second screen opens, then only its own report can settle it`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) },
            REPLACEMENT to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) },
            limits = ONE_REPORT_PER_WINDOW,
        )
        withClient(producer = producer) { client ->
            val pending = client.open(screen = HOME)
            val windowEnd = currentTime + WINDOW.inWholeMilliseconds
            client.report(screen = pending, height = FIRST_HEIGHT_DP)
            val settled = client.awaitScreen()
            client.report(screen = settled, height = LATER_HEIGHT_DP)
            runCurrent()

            // Act
            val replacement = client.open(screen = REPLACEMENT)
            client.report(screen = replacement, height = FUTURE_HEIGHT_DP)
            runCurrent()
            advanceTimeBy(delayTimeMillis = windowEnd - currentTime - TICK.inWholeMilliseconds)
            client.expectNoReply()
            advanceTimeBy(delayTime = TICK)
            val updated = client.awaitScreen()

            // Assert
            assertEquals(expected = windowEnd, actual = currentTime)
            assertTrue(actual = replacement.pending)
            assertTrue(actual = replacement.revision > settled.revision)
            assertEquals(expected = REPLACEMENT, actual = updated.screen)
            assertFalse(actual = updated.pending)
            assertEquals(expected = FUTURE_HEIGHT_DP, actual = updated.component().height)
        }
    }

    @Test
    fun `given a blocked send, when a replacement queues, then the held report is dropped`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) },
            REPLACEMENT to {},
            limits = ONE_REPORT_PER_WINDOW,
        )
        val sending = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val blockedScreen = CompletableDeferred<ProducerMessage.Screen>()
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(
                producer = producer,
                wrapServer = { server ->
                    FakeConnection(
                        delegate = server,
                        sending = sending,
                        releaseFirstScreen = release,
                        blockedScreen = blockedScreen,
                    )
                },
            ) { client ->
                client.request(screen = HOME)
                val pending = blockedScreen.awaitCompleted()
                client.report(screen = pending, height = FIRST_HEIGHT_DP)
                client.report(screen = pending, height = OVERSIZED_HEIGHT_DP)
                runCurrent()
                events.expectNoEvents()

                // Act
                client.request(screen = REPLACEMENT)
                runCurrent()
                advanceTimeBy(delayTime = WINDOW)
                runCurrent()

                // Assert
                events.expectNoEvents()
                release.complete(Unit)
                assertEquals(expected = HOME, actual = client.awaitScreen().screen)
                assertEquals(expected = REPLACEMENT, actual = client.awaitScreen().screen)
            }
            events.cancel()
        }
    }

    @Test
    fun `given an intrinsic query in a slot, when opened, then the screen is unavailable`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = CARD,
                    slots = mapOf(
                        CONTENT to {
                            Column(modifier = Modifier.width(intrinsicSize = IntrinsicSize.Max)) {
                                ConsumerComponent(catalogVersion = CATALOG, name = FOOTER)
                            }
                        },
                    ),
                )
            },
            REPLACEMENT to {},
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                // Act
                client.request(screen = HOME)
                val reply = client.awaitReply()
                val failure = events.awaitItem()
                val replacement = client.open(screen = REPLACEMENT)

                // Assert
                val unavailable = assertIs<ProducerMessage.ScreenUnavailable>(value = reply)
                val notSendable = assertIs<ProducerEvent.ScreenNotSendable>(value = failure)
                assertEquals(expected = HOME, actual = unavailable.screen)
                assertTrue(actual = "intrinsic size" in notSendable.reason)
                assertEquals(expected = REPLACEMENT, actual = replacement.screen)
            }
            events.cancel()
        }
    }

    @Test
    fun `given a pending layout keeps changing, when its round runs out, then it emits one event`() = runTest {
        // Arrange
        val producer = measuringProducer(
            HOME to {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = CARD,
                    slots = mapOf(CONTENT to { Box(modifier = Modifier.fillMaxHeight()) }),
                )
            },
            limits = ProducerLimits(measuringRounds = 0),
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                client.report(screen = first, height = FIRST_HEIGHT_DP, slots = slotSpace(height = FIRST_HEIGHT_DP))
                val pending = client.awaitScreen()
                assertTrue(actual = pending.pending)

                // Act
                val future = pending.measurement(
                    height = FUTURE_HEIGHT_DP,
                    slots = slotSpace(height = FUTURE_HEIGHT_DP),
                )
                client.send(message = future.copy(revision = pending.revision + FUTURE_REVISION_OFFSET))
                runCurrent()
                client.expectNoReply()
                events.expectNoEvents()
                client.report(screen = pending, height = LATER_HEIGHT_DP, slots = slotSpace(height = LATER_HEIGHT_DP))
                val held = client.awaitScreen()
                val limitEvent = events.awaitItem()
                client.report(screen = held, height = FUTURE_HEIGHT_DP)
                client.send(
                    message = held.measurement(height = FUTURE_HEIGHT_DP).copy(
                        components = listOf(held.component().size(height = FUTURE_HEIGHT_DP).copy(id = UNKNOWN_ID)),
                    ),
                )
                val refused = events.awaitItem()

                // Assert
                assertFalse(actual = held.pending)
                assertEquals(expected = LATER_HEIGHT_DP, actual = held.component().height)
                assertEquals(expected = ProducerEvent.LayoutNotSettled(screen = HOME), actual = limitEvent)
                assertEquals(expected = HOME, actual = assertIs<ProducerEvent.MessageRefused>(value = refused).screen)
                events.expectNoEvents()
            }
            events.cancel()
        }
    }

    @Test
    fun `given an oversized report, when received, then it emits a refusal and accepts a fitting size`() = runTest {
        // Arrange
        val producer = measuringProducer(HOME to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) })
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                val pending = client.open(screen = HOME)

                // Act
                client.report(screen = pending, height = OVERSIZED_HEIGHT_DP)
                val refused = events.awaitItem()
                client.report(screen = pending, height = FIRST_HEIGHT_DP)
                val settled = client.awaitScreen()

                // Assert
                assertEquals(expected = HOME, actual = assertIs<ProducerEvent.MessageRefused>(value = refused).screen)
                assertFalse(actual = settled.pending)
                assertEquals(expected = FIRST_HEIGHT_DP, actual = settled.component().height)
            }
            events.cancel()
        }
    }
}

private fun TestScope.measuringProducer(
    vararg screens: Pair<String, @Composable () -> Unit>,
    limits: ProducerLimits = ProducerLimits(),
) = screenProducer(screens = screens, limits = limits, environment = screenEnvironment(virtualScene = true))

private suspend fun ScreenClient.report(
    screen: ProducerMessage.Screen,
    height: Float,
    slots: Map<String, SlotSpace> = emptyMap(),
) {
    send(message = screen.measurement(height = height, slots = slots))
    acknowledge(screen = screen)
}

private suspend fun ScreenClient.acknowledge(screen: ProducerMessage.Screen) =
    send(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = false))

private fun ProducerMessage.Screen.component(name: String = CARD) =
    content.root.children.filterIsInstance<DocumentNode.Component>().single { it.name == name }

private fun ProducerMessage.Screen.measurement(
    height: Float,
    name: String = CARD,
    slots: Map<String, SlotSpace> = emptyMap(),
) = ConsumerMessage.ComponentMeasured(
    revision = revision,
    components = listOf(component(name = name).size(height = height, slots = slots)),
)

private fun DocumentNode.Component.size(height: Float, slots: Map<String, SlotSpace> = emptyMap()) =
    Measurement(id = id, width = WIDTH_DP, height = height, slots = slots)

private fun slotSpace(height: Float) = mapOf(CONTENT to SlotSpace(maxWidth = SLOT_WIDTH_DP, maxHeight = height))
