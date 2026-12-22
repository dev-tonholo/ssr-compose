package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val CARD_ID = 3
private const val OTHER_CARD_ID = 4
private const val CARD = "Card"
private const val TALL = "Tall"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DIFFERENT_HEIGHT_DP = 41f
private const val GROWN_HEIGHT_DP = 60f
private const val SETTLE_FRAMES = 10
private val POLL_INTERVAL = 16.milliseconds

class SsrScreenKeptSlotTest {
    @Test
    fun `given a kept slot and a gone host, when a new card grows as measured, then no old size is sent`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverEmptyShownScreen(connection = connection)
        var created = 0
        val bindings = ComponentBindings {
            bind(TALL) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp)) }
            bind(CARD) {
                remember { created++ }
                var height by remember { mutableStateOf(value = HEIGHT_DP) }
                Box(
                    modifier = Modifier
                        .size(width = WIDTH_DP.dp, height = height.dp)
                        .onSizeChanged { height = GROWN_HEIGHT_DP },
                )
            }
        }

        // Act
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            context = Dispatchers.Main,
            host = host::Host,
        ) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection, name = TALL)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.settle()
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
            scene.settle()
        }

        // Assert
        assertEquals(
            expected = listOf(Measurement(id = OTHER_CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP)),
            actual = connection.measured().filter { measurement -> measurement.id == OTHER_CARD_ID },
        )
        assertEquals(
            expected = listOf(ConsumerMessage.ScreenApplied(revision = THIRD_REVISION, shown = false)),
            actual = connection.applied().filter { applied -> applied.revision == THIRD_REVISION },
        )
        assertEquals(expected = 1, actual = created)
    }

    @Test
    fun `given a kept slot and a gone host, when a card writes at every measure, then it is measured twice`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverEmptyShownScreen(connection = connection)
        var passes = 0
        val bindings = ComponentBindings {
            bind(TALL) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp)) }
            bind(CARD) {
                var written by remember { mutableStateOf(value = 0) }
                Box(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            written = ++passes
                            val placeable = measurable.measure(constraints = constraints)
                            layout(width = placeable.width, height = placeable.height) {
                                placeable.place(x = 0, y = 0)
                            }
                        }
                        .size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp),
                )
            }
        }

        // Act
        var answered = false
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            context = Dispatchers.Main,
            host = host::Host,
        ) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection, name = TALL)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.settle()
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            answered = scene.renderUntil { connection.measured().any { it.id == OTHER_CARD_ID } }
            scene.settle()
        }

        // Assert
        assertTrue(actual = answered)
        assertEquals(expected = 2, actual = passes)
    }

    private fun deliverPendingCard(
        connection: FakeConnection,
        revision: Long = SECOND_REVISION,
        id: Int = CARD_ID,
        name: String = CARD,
    ) {
        val card = componentNode(id = id, name = name).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = revision,
                pending = true,
                content = documentOf(card),
            ),
        )
    }

    private fun deliverEmptyShownScreen(connection: FakeConnection) {
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = false,
                content = documentOf(),
            ),
        )
    }

    private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long): Boolean =
        renderUntil { connection.applied().any { applied -> applied.revision == revision } }

    private suspend fun ImageComposeScene.settle() {
        repeat(times = SETTLE_FRAMES) {
            render().close()
            delay(duration = POLL_INTERVAL)
        }
    }

    private fun FakeConnection.applied() =
        messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()

    private fun FakeConnection.measured() = messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.ComponentMeasured>()
        .flatMap { report -> report.components }
}
