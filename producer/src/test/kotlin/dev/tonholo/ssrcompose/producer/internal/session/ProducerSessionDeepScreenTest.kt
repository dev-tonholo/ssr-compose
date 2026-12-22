package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest

private const val DEEPEST_BOXES = 62
private const val TOO_MANY_BOXES = DEEPEST_BOXES + 1
private const val NESTED_BOX_DP = 1

class ProducerSessionDeepScreenTest {
    @Test
    fun `given a screen nested past the depth limit, when opened, then refuses it and sends a normal screen`() =
        runTest {
            // Arrange
            val disposed = CompletableDeferred<Unit>()
            val producer = screenProducer(
                HOME to {
                    DisposeInto(disposed = disposed)
                    NestedBoxes(count = TOO_MANY_BOXES)
                },
                DETAILS to {},
            )
            turbineScope {
                val events = producer.events.testIn(scope = backgroundScope)
                withClient(producer = producer) { client ->
                    // Act
                    client.request(screen = HOME)
                    val reply = client.awaitReply()
                    val event = events.awaitItem()
                    val disposedAtReply = disposed.isCompleted
                    val next = client.open(screen = DETAILS)

                    // Assert
                    assertUnavailable(actual = reply)
                    assertNotSendable(event = event, detail = "$MAX_NESTING_DEPTH levels")
                    assertTrue(actual = disposedAtReply)
                    assertEquals(expected = DETAILS, actual = next.screen)
                }
                events.cancel()
            }
        }

    @Test
    fun `given a screen just under the depth limit, when opened, then it is sent`() = runTest {
        // Arrange
        val producer = screenProducer(HOME to { NestedBoxes(count = DEEPEST_BOXES) })

        withClient(producer = producer) { client ->
            // Act
            val screen = client.open(screen = HOME)

            // Assert
            assertEquals(expected = DEEPEST_BOXES, actual = screen.content.root.boxesBelow())
        }
    }

    @Test
    fun `given an open screen, when it grows past the depth limit, then refuses and disposes it`() = runTest {
        // Arrange
        val disposed = CompletableDeferred<Unit>()
        val boxes = mutableStateOf(value = 1)
        val producer = screenProducer(
            HOME to {
                DisposeInto(disposed = disposed)
                NestedBoxes(count = boxes.value)
            },
            DETAILS to {},
        )
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))

                // Act
                boxes.value = TOO_MANY_BOXES
                val reply = client.awaitReply()
                val event = events.awaitItem()
                val disposedAtReply = disposed.isCompleted
                val next = client.open(screen = DETAILS)

                // Assert
                assertUnavailable(actual = reply)
                assertNotSendable(event = event, detail = "$MAX_NESTING_DEPTH levels")
                assertTrue(actual = disposedAtReply)
                assertEquals(expected = DETAILS, actual = next.screen)
            }
            events.cancel()
        }
    }
}

private fun DocumentNode.Box.boxesBelow(): Int =
    generateSequence(seed = this) { box -> box.children.singleOrNull() as? DocumentNode.Box }.count() - 1

@Composable
private fun NestedBoxes(count: Int, modifier: Modifier = Modifier) {
    if (count == 0) return
    Box(modifier = modifier.size(size = NESTED_BOX_DP.dp).background(color = Color.White)) {
        NestedBoxes(count = count - 1)
    }
}
