package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay

private const val REJECTED_REVISION = 1L
private const val NEXT_REVISION = 2L
private const val REJECTED_ID = 3
private const val CARD_ID = 4
private const val CARD = "Card"
private const val TALL = "Tall"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val TALL_HEIGHT_DP = 41f
private const val GROWN_HEIGHT_DP = 60f
private const val SETTLE_FRAMES = 10
private val POLL_INTERVAL = 16.milliseconds

class SsrScreenKeptSlotTest {
    @Test
    fun `given a kept slot and a gone host, when a new card grows as measured, then no old size is sent`() {
        listOf(false, true).forEach { laidOut ->
            // Arrange
            var created = 0
            val card: @Composable () -> Unit = {
                remember { created++ }
                var height by remember { mutableStateOf(value = HEIGHT_DP) }
                Box(
                    modifier = Modifier
                        .size(width = WIDTH_DP.dp, height = height.dp)
                        .onSizeChanged { height = GROWN_HEIGHT_DP },
                )
            }

            // Act
            val messages = messagesAfterRejection(laidOut = laidOut, card = card)

            // Assert
            assertEquals(
                expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP)),
                actual = messages.measurementsOf(id = CARD_ID),
            )
            assertEquals(
                expected = listOf(ConsumerMessage.ScreenApplied(revision = NEXT_REVISION, shown = false)),
                actual = messages.answersFor(revision = NEXT_REVISION),
            )
            assertEquals(expected = 1, actual = created)
        }
    }

    @Test
    fun `given a kept slot and a gone host, when a part composed late grows a card, then no old size is sent`() {
        // Arrange
        val card: @Composable () -> Unit = {
            var height by remember { mutableStateOf(value = HEIGHT_DP) }
            BoxWithConstraints(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp)) {
                LaunchedEffect(Unit) { height = GROWN_HEIGHT_DP }
            }
        }

        // Act
        val messages = messagesAfterRejection(card = card)

        // Assert
        assertEquals(
            expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP)),
            actual = messages.measurementsOf(id = CARD_ID),
        )
        assertEquals(
            expected = listOf(ConsumerMessage.ScreenApplied(revision = NEXT_REVISION, shown = false)),
            actual = messages.answersFor(revision = NEXT_REVISION),
        )
    }

    @Test
    fun `given a kept slot and a gone host, when a card writes at every measure, then it is measured twice`() {
        // Arrange
        var passes = 0
        val card: @Composable () -> Unit = {
            var written by remember { mutableStateOf(value = 0) }
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        written = ++passes
                        val placeable = measurable.measure(constraints = constraints)
                        layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
                    }
                    .size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp),
            )
        }

        // Act
        messagesAfterRejection(card = card)

        // Assert
        assertEquals(expected = 2, actual = passes)
    }

    /** Offers [card] to a stopped host after a rejected one. With [laidOut], a layout used the slot that stays. */
    private fun messagesAfterRejection(laidOut: Boolean = false, card: @Composable () -> Unit): List<ConsumerMessage> {
        val connection = FakeConnection()
        val host = GoneHost()
        connection.deliver(message = ACCEPTED)
        val bindings = ComponentBindings {
            bind(TALL) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = TALL_HEIGHT_DP.dp)) }
            bind(CARD) { card() }
        }
        runSsrScreen(connection = connection, bindings = bindings, context = Dispatchers.Main, host = host::Host) {
            it.render().close()
            if (!laidOut) host.measures = false
            connection.offer(revision = REJECTED_REVISION, id = REJECTED_ID, name = TALL)
            it.renderUntil { connection.messagesAfterIntroduction().any { m -> m is ConsumerMessage.ScreenApplied } }
            host.measures = false
            it.render().close()
            connection.offer(revision = NEXT_REVISION, id = CARD_ID, name = CARD)
            repeat(times = SETTLE_FRAMES) { _ ->
                it.render().close()
                delay(duration = POLL_INTERVAL)
            }
        }
        return connection.messagesAfterIntroduction()
    }

    private fun FakeConnection.offer(revision: Long, id: Int, name: String) {
        val card = componentNode(id = id, name = name).copy(width = WIDTH_DP, height = HEIGHT_DP, measured = false)
        val content = documentOf(card)
        deliver(
            message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = true, content = content),
        )
    }
}

private fun List<ConsumerMessage>.measurementsOf(id: Int) = filterIsInstance<ConsumerMessage.ComponentMeasured>()
    .flatMap { report -> report.components }
    .filter { measurement -> measurement.id == id }

private fun List<ConsumerMessage>.answersFor(revision: Long) = filterIsInstance<ConsumerMessage.ScreenApplied>()
    .filter { applied -> applied.revision == revision }
