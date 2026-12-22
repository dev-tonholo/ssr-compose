package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val FOURTH_REVISION = 4L
private const val OTHER_CARD_ID = 4
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DIFFERENT_HEIGHT_DP = 41f
private const val SETTLE_FRAMES = 10
private val POLL_INTERVAL = 16.milliseconds

class SsrScreenNotMeasuredTest {
    @Test
    fun `given a host that stopped measuring, when a rejected document arrives, then it is answered`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)

        // Act
        var answered = false
        runSsrScreen(
            connection = connection,
            bindings = cardBindings(heightDp = DIFFERENT_HEIGHT_DP),
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection)
            answered = scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertTrue(actual = answered)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false),
            actual = connection.applied().last(),
        )
    }

    @Test
    fun `given a host that stopped measuring, when documents replace each other, then a component keeps its state`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        var created = 0
        var starts = 0
        var disposed = 0
        val bindings = ComponentBindings {
            bind(CARD) {
                remember { created++ }
                LaunchedEffect(Unit) { starts++ }
                DisposableEffect(Unit) { onDispose { disposed++ } }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp))
            }
        }

        // Act
        var lives = emptyList<Int>()
        runSsrScreen(connection = connection, bindings = bindings, host = host::Host) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            listOf(SECOND_REVISION, THIRD_REVISION, FOURTH_REVISION).forEach { revision ->
                deliverPendingCard(connection = connection, revision = revision)
                scene.awaitApplied(connection = connection, revision = revision)
                scene.settle()
            }
            lives = listOf(created, starts, disposed)
        }

        // Assert
        assertEquals(expected = listOf(1, 1, 0), actual = lives)
        assertEquals(
            expected = listOf(SECOND_REVISION, THIRD_REVISION, FOURTH_REVISION)
                .map { revision -> ConsumerMessage.ScreenApplied(revision = revision, shown = false) },
            actual = connection.applied().drop(n = 1),
        )
    }

    private suspend fun ImageComposeScene.settle() {
        repeat(times = SETTLE_FRAMES) {
            render().close()
            delay(duration = POLL_INTERVAL)
        }
    }

    private fun deliverShownText(connection: FakeConnection) {
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = false,
                content = documentOf(
                    DocumentNode.Text(
                        id = TEXT_ID,
                        x = 0f,
                        y = 0f,
                        width = WIDTH_DP,
                        height = HEIGHT_DP,
                        text = OLD_TEXT,
                        style = plainStyle(),
                    ),
                ),
            ),
        )
    }

    private fun deliverPendingCard(
        connection: FakeConnection,
        revision: Long = SECOND_REVISION,
        id: Int = CARD_ID,
    ) {
        val card = componentNode(id = id, name = CARD).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = false,
        )
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = revision,
                pending = true,
                content = documentOf(card),
            ),
        )
    }

    private fun cardBindings(heightDp: Float) = ComponentBindings {
        bind(CARD) {
            Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = heightDp.dp)) {
                BasicText(text = CARD_TEXT)
            }
        }
    }

    private suspend fun ImageComposeScene.awaitShownAndAnswered(connection: FakeConnection) {
        assertTrue(actual = awaitText(text = OLD_TEXT))
        assertTrue(actual = awaitApplied(connection = connection, revision = FIRST_REVISION))
    }

    private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long): Boolean =
        renderUntil { connection.applied().any { applied -> applied.revision == revision } }

    private fun FakeConnection.applied() =
        messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()
}

/** Keeps its content composed, and measures it only while [measures] holds, as a view that is gone does. */
private class GoneHost {
    var measures by mutableStateOf(value = true)

    @Composable
    fun Host(content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            if (!measures) return@Layout layout(width = 0, height = 0) {}
            val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
            layout(width = constraints.maxWidth, height = constraints.maxHeight) {
                placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }
    }
}
