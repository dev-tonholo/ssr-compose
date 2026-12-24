package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.LocalSwitcher
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.testing.ShownText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val SHORT_DP = 20
private const val TALL_DP = 60
private const val WITHIN_THE_WINDOW_MS = 900

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionSwitcherTest {
    @Test
    fun `given a sent switcher, when Switched arrives, then the next screen selects it and moves what follows`() =
        runTest {
            // Arrange
            val producer = switcherProducer()

            withClient(producer = producer) { client ->
                val first = client.openAndApply()
                assertEquals(expected = 0 to SHORT_DP.toFloat(), actual = first.selectedAndTextTop())

                // Act
                client.switch(switcher = first.switcher().id, variant = 1)

                // Assert
                assertEquals(expected = 1 to TALL_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop())
            }
        }

    @Test
    fun `given an unknown switcher, when Switched arrives, then it is reported and nothing is sent`() = runTest {
        // Arrange
        val producer = switcherProducer()

        producer.events.test {
            withClient(producer = producer) { client ->
                val first = client.openAndApply()

                // Act
                client.switch(switcher = first.switcher().id + 1000, variant = 1)
                advanceUntilIdle()

                // Assert
                assertRefused(actual = awaitItem(), reason = "a switch for a switcher the screen does not have")
                client.expectNoReply()
            }
        }
    }

    @Test
    fun `given a variant out of range, when Switched arrives, then it is refused and nothing is sent`() = runTest {
        // Arrange
        val producer = switcherProducer()

        producer.events.test {
            withClient(producer = producer) { client ->
                val first = client.openAndApply()

                // Act
                client.switch(switcher = first.switcher().id, variant = 3)
                advanceUntilIdle()

                // Assert
                assertRefused(actual = awaitItem(), reason = "a variant the switcher does not have")
                client.expectNoReply()
            }
        }
    }

    @Test
    fun `given the limit is used up, when two switches arrive, then the last applies in the next window`() = runTest {
        // Arrange
        val producer = switcherProducer(callbacksPerSecond = 1)

        withClient(producer = producer) { client ->
            val switcher = client.openAndApply().switcher().id
            client.switch(switcher = switcher, variant = 1)
            client.apply(screen = client.awaitScreen())

            // Act
            client.switch(switcher = switcher, variant = 2)
            client.switch(switcher = switcher, variant = 0)
            advanceTimeBy(delayTime = WITHIN_THE_WINDOW_MS.milliseconds)
            client.expectNoReply()

            // Assert
            assertEquals(expected = 0 to SHORT_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop())
        }
    }

    @Test
    fun `given a frame in flight, when Switched arrives, then the screen after the acknowledgement selects it`() =
        runTest {
            // Arrange
            val producer = switcherProducer()

            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)

                // Act
                client.switch(switcher = first.switcher().id, variant = 1)
                advanceUntilIdle()
                client.expectNoReply()
                client.apply(screen = first)

                // Assert
                assertEquals(expected = 1 to TALL_DP.toFloat(), actual = client.awaitScreen().selectedAndTextTop())
            }
        }

    @Test
    fun `given another screen was opened, when a switch for the old one arrives, then it is reported`() = runTest {
        // Arrange
        val producer = switcherProducer()

        producer.events.test {
            withClient(producer = producer) { client ->
                val old = client.openAndApply().switcher().id

                // Act
                client.request(screen = DETAILS)
                client.switch(switcher = old, variant = 1)
                advanceUntilIdle()

                // Assert
                assertEquals(
                    expected = ProducerEvent.MessageRefused(
                        screen = DETAILS,
                        reason = "a switch for a switcher the screen does not have",
                    ),
                    actual = awaitItem(),
                )
                client.awaitScreen()
            }
        }
    }

    @Test
    fun `given a patch that added a switcher, when Switched arrives, then it selects the variant`() =
        runTest {
            // Arrange
            var showSwitcher by mutableStateOf(value = false)
            val producer = screenProducer(
                HOME to {
                    Column {
                        if (showSwitcher) {
                            LocalSwitcher(variants = 2) { variant ->
                                val height = if (variant == 1) TALL_DP else SHORT_DP
                                Box(modifier = Modifier.size(width = SHORT_DP.dp, height = height.dp))
                            }
                        }
                        repeat(times = 6) { index -> ShownText(text = "row $index") }
                    }
                },
                limits = ProducerLimits(sceneTaskLimit = UNWATCHED_SCENE_TASKS),
                environment = screenEnvironment(virtualScene = true),
            )

            withClient(producer = producer) { client ->
                client.openAndApply()
                showSwitcher = true
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                val added = patch.content.lists.flatMap { list -> list.splices }.flatMap { splice -> splice.insert }
                val switcherId = added.filterIsInstance<DocumentNode.Switcher>().single().id
                client.send(message = ConsumerMessage.ScreenApplied(revision = patch.revision, shown = true))

                // Act
                client.switch(switcher = switcherId, variant = 1)
                val next = client.awaitReply()

                // Assert
                val nextPatch = assertIs<ProducerMessage.ScreenPatch>(value = next)
                val updated = nextPatch.content.nodes.filterIsInstance<DocumentNode.Switcher>().single()
                assertEquals(expected = 1, actual = updated.selected)
            }
        }

    @Test
    fun `given a patch that removed the switcher, when Switched arrives, then it is refused`() =
        runTest {
            // Arrange
            var showSwitcher by mutableStateOf(value = true)
            val producer = screenProducer(
                HOME to {
                    Column {
                        if (showSwitcher) {
                            LocalSwitcher(variants = 2) {
                                Box(modifier = Modifier.size(width = SHORT_DP.dp, height = SHORT_DP.dp))
                            }
                        }
                        repeat(times = 6) { index -> ShownText(text = "row $index") }
                    }
                },
                limits = ProducerLimits(sceneTaskLimit = UNWATCHED_SCENE_TASKS),
                environment = screenEnvironment(virtualScene = true),
            )

            producer.events.test {
                withClient(producer = producer) { client ->
                    val first = client.openAndApply()
                    val oldSwitcherId = first.switcher().id
                    showSwitcher = false
                    val patch = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                    client.send(message = ConsumerMessage.ScreenApplied(revision = patch.revision, shown = true))

                    // Act
                    client.switch(switcher = oldSwitcherId, variant = 1)
                    advanceUntilIdle()

                    // Assert
                    assertRefused(actual = awaitItem(), reason = "a switch for a switcher the screen does not have")
                    client.expectNoReply()
                }
            }
        }

    private val content: @Composable () -> Unit = {
        Column {
            LocalSwitcher(variants = 3) { variant ->
                val height = if (variant == 1) TALL_DP else SHORT_DP
                val size = Modifier.size(width = SHORT_DP.dp, height = height.dp)
                Box(modifier = size.switchTo(variant = (variant + 1) % 3))
            }
            ShownText(text = "below")
        }
    }

    private fun TestScope.switcherProducer(callbacksPerSecond: Int = 100): Producer = screenProducer(
        HOME to content,
        DETAILS to content,
        limits = ProducerLimits(callbacksPerSecond = callbacksPerSecond, sceneTaskLimit = UNWATCHED_SCENE_TASKS),
        environment = screenEnvironment(virtualScene = true),
    )

    private suspend fun ScreenClient.openAndApply(): ProducerMessage.Screen =
        open(screen = HOME).also { first -> apply(screen = first) }

    private suspend fun ScreenClient.apply(screen: ProducerMessage.Screen) =
        send(message = ConsumerMessage.ScreenApplied(revision = screen.revision, shown = true))

    private suspend fun ScreenClient.switch(switcher: Int, variant: Int) =
        send(message = ConsumerMessage.Switched(switcher = switcher, variant = variant))

    private fun ProducerMessage.Screen.switcher(): DocumentNode.Switcher =
        content.root.children.filterIsInstance<DocumentNode.Switcher>().single()

    private fun ProducerMessage.Screen.selectedAndTextTop(): Pair<Int, Float> =
        switcher().selected to content.root.children.filterIsInstance<DocumentNode.Text>().single().y

    private fun assertRefused(actual: ProducerEvent, reason: String) =
        assertEquals(expected = ProducerEvent.MessageRefused(screen = HOME, reason = reason), actual = actual)
}
