package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.testing.ShownText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val STATE_WRITES = 10
private const val OTHER_REVISION_OFFSET = 99L
private const val FRAMES_TO_ACKNOWLEDGE = 3

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionWindowTest {
    @Test
    fun `given a frame out and ten state writes, when time passes, then no second frame is sent`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val producer = windowProducer(HOME to { ShownText(text = "$counter") })

        withClient(producer = producer) { client ->
            client.open(screen = HOME)

            // Act
            repeat(times = STATE_WRITES) { counter++ }
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
        }
    }

    @Test
    fun `given ten state writes behind a frame, when it is acknowledged, then one frame shows the latest state`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = windowProducer(HOME to { ShownText(text = "$counter") })

            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                repeat(times = STATE_WRITES) { counter++ }
                advanceUntilIdle()

                // Act
                client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))
                val second = client.awaitScreen()
                advanceUntilIdle()

                // Assert
                assertEquals(expected = "$STATE_WRITES", actual = second.text())
                assertTrue(actual = second.revision > first.revision)
                client.expectNoReply()
            }
        }

    @Test
    fun `given a frame out, when another revision is acknowledged, then no frame is sent`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val producer = windowProducer(HOME to { ShownText(text = "$counter") })

        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)
            counter++
            advanceUntilIdle()

            // Act
            client.send(
                message = ConsumerMessage.ScreenApplied(
                    revision = first.revision + OTHER_REVISION_OFFSET,
                    shown = true,
                ),
            )
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
        }
    }

    @Test
    fun `given a frame out, when PatchNotApplied names it, then nothing changes until it is acknowledged`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val producer = windowProducer(HOME to { ShownText(text = "$counter") })

        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)
            counter++
            advanceUntilIdle()

            // Act
            client.send(message = ConsumerMessage.PatchNotApplied(revision = first.revision))
            advanceUntilIdle()

            // Assert
            client.expectNoReply()
            client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))
            assertEquals(expected = "1", actual = client.awaitScreen().text())
        }
    }

    @Test
    fun `given a screen with no app component, when each frame is acknowledged, then the next one follows`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = windowProducer(HOME to { ShownText(text = "$counter") })

            withClient(producer = producer) { client ->
                var frame = client.open(screen = HOME)

                // Act
                val texts = (1..FRAMES_TO_ACKNOWLEDGE).map { step ->
                    val text = frame.text()
                    counter = step
                    advanceUntilIdle()
                    client.send(message = ConsumerMessage.ScreenApplied(revision = frame.revision, shown = true))
                    frame = client.awaitScreen()
                    text
                }

                // Assert
                assertEquals(expected = listOf("0", "1", "2"), actual = texts)
                assertEquals(expected = "$FRAMES_TO_ACKNOWLEDGE", actual = frame.text())
            }
        }
}

private fun TestScope.windowProducer(vararg screens: Pair<String, @Composable () -> Unit>) =
    screenProducer(screens = screens, environment = screenEnvironment(virtualScene = true))

private fun ProducerMessage.Screen.text(): String =
    assertIs<DocumentNode.Text>(value = content.root.children.single()).text
