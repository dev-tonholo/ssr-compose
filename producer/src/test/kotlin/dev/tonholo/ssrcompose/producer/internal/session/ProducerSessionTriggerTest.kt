package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.Tappable
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.tapActions
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val LONGEST_ACTION_ID = 32
private const val QUEUE_SIZE = 100
private val UNKNOWN = ActionId(value = "c0")

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionTriggerTest {
    private var taps by mutableIntStateOf(value = 0)
    private val home: @Composable () -> Unit = {
        Tappable { taps++ }
        ShownText(text = "$taps")
    }

    @Test
    fun `given a sent screen with a click, when a trigger names it, then the next screen shows the change`() = runTest {
        // Arrange
        val producer = triggerProducer()

        withClient(producer = producer) { client ->
            val tap = client.openAndApply()

            // Act
            client.trigger(action = tap)

            // Assert
            assertEquals(expected = listOf("1"), actual = client.awaitScreen().content.root.texts())
        }
    }

    @Test
    fun `given an action the screen does not have, when triggered, then it is reported and the session goes on`() =
        runTest {
            // Arrange
            val producer = triggerProducer()

            producer.events.test {
                withClient(producer = producer) { client ->
                    val tap = client.openAndApply()

                    // Act
                    client.trigger(action = UNKNOWN)

                    // Assert
                    assertEquals(
                        expected = ProducerEvent.TriggerIgnored(action = UNKNOWN, screen = HOME),
                        actual = awaitItem(),
                    )
                    client.trigger(action = tap)
                    assertEquals(expected = listOf("1"), actual = client.awaitScreen().content.root.texts())
                }
            }
        }

    @Test
    fun `given a lambda that writes and throws, when triggered, then nothing is sent and the failure is reported`() =
        runTest {
            // Arrange
            val failure = IllegalStateException("the server's lambda failed")
            val producer = triggerProducer(
                screen = {
                    Tappable {
                        taps++
                        throw failure
                    }
                    ShownText(text = "$taps")
                },
            )

            producer.events.test {
                withClient(producer = producer) { client ->
                    val tap = client.openAndApply()

                    // Act
                    client.trigger(action = tap)
                    advanceUntilIdle()

                    // Assert
                    val event = assertIs<ProducerEvent.ActionFailed>(value = awaitItem())
                    assertEquals(expected = tap, actual = event.action)
                    assertSame(expected = failure, actual = event.cause)
                    client.expectNoReply()
                }
            }
        }

    @Test
    fun `given a trigger with an argument, when it arrives, then it is refused and nothing runs`() = runTest {
        // Arrange
        val producer = triggerProducer()

        producer.events.test {
            withClient(producer = producer) { client ->
                val tap = client.openAndApply()

                // Act
                client.trigger(action = tap, arguments = listOf(DataValue.Text(value = "extra")))
                advanceUntilIdle()

                // Assert
                assertEquals(expected = ProducerEvent.TriggerRefused(action = tap, screen = HOME), actual = awaitItem())
                assertEquals(expected = 0, actual = taps)
                client.expectNoReply()
            }
        }
    }

    @Test
    fun `given the limit is used up, when a trigger arrives, then it is dropped and reported`() = runTest {
        // Arrange
        val producer = triggerProducer(callbacksPerSecond = 1)

        producer.events.test {
            withClient(producer = producer) { client ->
                val tap = client.openAndApply()
                client.trigger(action = tap)

                // Act
                client.trigger(action = tap)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = ProducerEvent.TriggerDropped(action = tap, screen = HOME), actual = awaitItem())
                assertEquals(expected = 1, actual = taps)
            }
        }
    }

    @Test
    fun `given an action ID of 33 characters, when it arrives, then it is refused`() = runTest {
        // Arrange
        val producer = triggerProducer()

        producer.events.test {
            withClient(producer = producer) { client ->
                client.openAndApply()

                // Act
                client.trigger(action = ActionId(value = "c".repeat(n = LONGEST_ACTION_ID + 1)))

                // Assert
                assertRefused(reason = "an action ID too long")
                val longest = ActionId(value = "c".repeat(n = LONGEST_ACTION_ID))
                client.trigger(action = longest)
                assertEquals(
                    expected = ProducerEvent.TriggerIgnored(action = longest, screen = HOME),
                    actual = awaitItem(),
                )
            }
        }
    }

    @Test
    fun `given no open screen, when a trigger arrives, then nothing happens`() = runTest {
        // Arrange
        val producer = triggerProducer(callbacksPerSecond = 1)

        producer.events.test {
            withClient(producer = producer) { client ->
                // Act
                client.trigger(action = UNKNOWN)
                advanceUntilIdle()

                // Assert
                expectNoEvents()
                client.trigger(action = client.openAndApply())
                assertEquals(expected = listOf("1"), actual = client.awaitScreen().content.root.texts())
                expectNoEvents()
            }
        }
    }

    @Test
    fun `given a new screen waiting for the old frame to leave, when triggered, then the old screen runs it`() =
        runTest {
            // Arrange
            val sending = CompletableDeferred<Unit>()
            val blocked = CompletableDeferred<ProducerMessage.Screen>()
            val producer = triggerProducer()

            withClient(
                producer = producer,
                wrapServer = { FakeConnection(delegate = it, sending = sending, blockedScreen = blocked) },
            ) { client ->
                client.request(screen = HOME)
                advanceUntilIdle()
                val tap = blocked.await().content.root.tapActions().first()
                client.request(screen = DETAILS)

                // Act
                client.trigger(action = tap)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = 1, actual = taps)
            }
        }

    @Test
    fun `given a screen whose trigger queue is full, when one more arrives, then it is dropped and reported`() =
        runTest {
            // Arrange
            val events = MutableSharedFlow<ProducerEvent>(replay = 1)
            val triggers = Triggers(
                budget = TriggerBudget(perSecond = Int.MAX_VALUE, timeSource = TestTimeSource()),
                events = events,
            )
            val live = testLiveScreen {}
            val screen = OpenedScreen(name = HOME, screen = live, setupFor = { liveSetup() }, scope = backgroundScope)
            val message = ConsumerMessage.Trigger(action = UNKNOWN, arguments = emptyList())
            repeat(times = QUEUE_SIZE) { triggers.receive(screen = screen, message = message) }
            assertEquals(expected = emptyList(), actual = events.replayCache)

            // Act
            triggers.receive(screen = screen, message = message)

            // Assert
            assertEquals(
                expected = listOf<ProducerEvent>(ProducerEvent.TriggerDropped(action = UNKNOWN, screen = HOME)),
                actual = events.replayCache,
            )
        }

    @Test
    fun `given no trigger left this second, when an action ID of 33 characters arrives, then no event carries it`() =
        runTest {
            // Arrange
            val events = MutableSharedFlow<ProducerEvent>(replay = 1)
            val triggers = Triggers(
                budget = TriggerBudget(perSecond = 1, timeSource = TestTimeSource()),
                events = events,
            )
            val live = testLiveScreen {}
            val screen = OpenedScreen(name = HOME, screen = live, setupFor = { liveSetup() }, scope = backgroundScope)
            triggers.receive(
                screen = screen,
                message = ConsumerMessage.Trigger(action = UNKNOWN, arguments = emptyList()),
            )
            val tooLong = ActionId(value = "c".repeat(n = LONGEST_ACTION_ID + 1))

            // Act
            triggers.receive(
                screen = screen,
                message = ConsumerMessage.Trigger(action = tooLong, arguments = emptyList()),
            )

            // Assert
            assertEquals(expected = emptyList(), actual = events.replayCache)
        }

    @Test
    fun `given a limit of 2, when five action IDs of 33 characters arrive, then two are reported`() = runTest {
        // Arrange
        val events = MutableSharedFlow<ProducerEvent>(replay = 5)
        val triggers = Triggers(
            budget = TriggerBudget(perSecond = 2, timeSource = TestTimeSource()),
            events = events,
        )
        val live = testLiveScreen {}
        val screen = OpenedScreen(name = HOME, screen = live, setupFor = { liveSetup() }, scope = backgroundScope)
        val tooLong = ActionId(value = "c".repeat(n = LONGEST_ACTION_ID + 1))
        val message = ConsumerMessage.Trigger(action = tooLong, arguments = emptyList())

        // Act
        repeat(times = 5) { triggers.receive(screen = screen, message = message) }

        // Assert
        val refused = ProducerEvent.MessageRefused(screen = HOME, reason = "an action ID too long")
        assertEquals(expected = listOf<ProducerEvent>(refused, refused), actual = events.replayCache)
    }

    private suspend fun ReceiveTurbine<ProducerEvent>.assertRefused(reason: String) = assertEquals(
        expected = ProducerEvent.MessageRefused(screen = HOME, reason = reason),
        actual = awaitItem(),
    )

    private fun TestScope.triggerProducer(
        screen: @Composable () -> Unit = home,
        callbacksPerSecond: Int = 100,
    ): Producer = screenProducer(
        HOME to screen,
        DETAILS to {},
        limits = ProducerLimits(callbacksPerSecond = callbacksPerSecond, sceneTaskLimit = UNWATCHED_SCENE_TASKS),
        environment = screenEnvironment(virtualScene = true),
    )

    private suspend fun ScreenClient.openAndApply(): ActionId {
        val first = open(screen = HOME)
        send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))
        return first.content.root.tapActions().single()
    }

    private suspend fun ScreenClient.trigger(action: ActionId, arguments: List<DataValue> = emptyList()) =
        send(message = ConsumerMessage.Trigger(action = action, arguments = arguments))
}
