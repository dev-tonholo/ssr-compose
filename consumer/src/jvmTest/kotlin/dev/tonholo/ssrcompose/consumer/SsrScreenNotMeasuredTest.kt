package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val OTHER_CARD_ID = 4
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DIFFERENT_HEIGHT_DP = 41f
private const val GROWN_HEIGHT_DP = 60f
private const val SETTLE_FRAMES = 10
private val TAKE_TIMEOUT = 5.seconds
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
        assertRejected(connection = connection)
    }

    @Test
    fun `given a host that stopped measuring, when a document replaces one, then it is measured too`() {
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
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            answered = scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
        }

        // Assert
        assertTrue(actual = answered)
        assertEquals(
            expected = listOf(Measurement(id = OTHER_CARD_ID, width = WIDTH_DP, height = DIFFERENT_HEIGHT_DP)),
            actual = connection.messagesAfterIntroduction()
                .filterIsInstance<ConsumerMessage.ComponentMeasured>()
                .last()
                .components,
        )
    }

    @Test
    fun `given a slot a layout uses, when the host stops and a document arrives, then it is measured`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)

        // Act
        var reported = false
        runSsrScreen(
            connection = connection,
            bindings = cardBindings(heightDp = DIFFERENT_HEIGHT_DP),
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            deliverPendingCard(connection = connection)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
            reported = scene.renderUntil { connection.measured().any { it.id == OTHER_CARD_ID } }
        }

        // Assert
        assertTrue(actual = reported)
        assertEquals(
            expected = Measurement(id = OTHER_CARD_ID, width = WIDTH_DP, height = DIFFERENT_HEIGHT_DP),
            actual = connection.measured().last(),
        )
    }

    @Test
    fun `given a live screen a frame behind, when a rejected document arrives unmeasured, then it is answered`() {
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
            connection.deliver(
                message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
            )
            deliverPendingCard(connection = connection)
            connection.awaitTaken()
            answered = scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertTrue(actual = answered)
        assertRejected(connection = connection)
    }

    @Test
    fun `given a host that stopped measuring, when a matching document arrives, then it shows once measured`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)

        // Act
        var answeredWhileGone = true
        var shown = false
        runSsrScreen(
            connection = connection,
            bindings = cardBindings(heightDp = HEIGHT_DP),
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection)
            connection.awaitTaken()
            repeat(times = 10) {
                scene.render().close()
                delay(duration = POLL_INTERVAL)
            }
            answeredWhileGone = connection.applied().any { it.revision == SECOND_REVISION }
            host.measures = true
            shown = scene.awaitText(text = CARD_TEXT) &&
                scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertFalse(actual = answeredWhileGone)
        assertTrue(actual = shown)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = connection.applied().last(),
        )
    }

    @Test
    fun `given a host that stopped measuring, when a component grows from an effect, then its new size is sent`() {
        assertGrownSizeIsSent(beforeArrival = {})
    }

    @Test
    fun `given a live screen a frame behind, when an unmeasured component grows, then its new size is sent`() {
        assertGrownSizeIsSent(
            beforeArrival = { connection ->
                connection.deliver(
                    message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
                )
            },
        )
    }

    @Test
    fun `given a host that stopped measuring, when a component writes in every frame, then its size is sent`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
                var frames by remember { mutableStateOf(value = 0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        frames++
                        withFrameNanos {}
                    }
                }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp)) {
                    BasicText(text = "$frames")
                }
            }
        }

        // Act
        var sent = emptyList<Measurement>()
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            context = Dispatchers.Main,
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection)
            scene.renderUntil { connection.measured().isNotEmpty() }
            sent = connection.measured()
        }

        // Assert
        assertEquals(
            expected = Measurement(id = CARD_ID, width = WIDTH_DP, height = DIFFERENT_HEIGHT_DP),
            actual = sent.lastOrNull(),
        )
    }

    @Test
    fun `given a visible host, when a rejected document follows a rejected one, then it is measured once`() {
        // Arrange
        val connection = FakeConnection()
        var passes = 0
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
                Box(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            passes++
                            val placeable = measurable.measure(constraints = constraints)
                            layout(width = placeable.width, height = placeable.height) {
                                placeable.place(x = 0, y = 0)
                            }
                        }
                        .size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp),
                )
            }
        }

        // Act
        var passesOfTheSecond = 0
        runSsrScreen(connection = connection, bindings = bindings, context = Dispatchers.Main) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            deliverPendingCard(connection = connection)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.settle()
            passes = 0
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
            scene.settle()
            passesOfTheSecond = passes
        }

        // Assert
        assertEquals(expected = 1, actual = passesOfTheSecond)
    }

    private suspend fun ImageComposeScene.settle() {
        repeat(times = SETTLE_FRAMES) {
            render().close()
            delay(duration = POLL_INTERVAL)
        }
    }

    private fun assertGrownSizeIsSent(beforeArrival: (FakeConnection) -> Unit) {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
                var height by remember { mutableStateOf(value = HEIGHT_DP) }
                LaunchedEffect(Unit) { height = GROWN_HEIGHT_DP }
                Box { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp)) }
            }
        }

        // Act
        var reportedWhileGone = emptyList<Measurement>()
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            context = Dispatchers.Main,
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            beforeArrival(connection)
            deliverPendingCard(connection = connection)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.renderUntil { connection.measured().isNotEmpty() }
            reportedWhileGone = connection.measured()
            host.measures = true
            scene.settle()
        }

        // Assert
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false),
            actual = connection.applied().last(),
        )
        val grown = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP))
        assertEquals(expected = grown, actual = reportedWhileGone)
        assertEquals(expected = grown, actual = connection.measured())
    }

    private fun FakeConnection.measured() = messagesAfterIntroduction()
        .filterIsInstance<ConsumerMessage.ComponentMeasured>()
        .flatMap { report -> report.components }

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

    private fun assertRejected(connection: FakeConnection) {
        val messages = connection.messagesAfterIntroduction()
        assertEquals(
            expected = setOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = DIFFERENT_HEIGHT_DP)),
            actual = messages.filterIsInstance<ConsumerMessage.ComponentMeasured>()
                .flatMap { report -> report.components }
                .toSet(),
        )
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false),
            actual = connection.applied().last(),
        )
    }

    private suspend fun FakeConnection.awaitTaken() {
        withTimeout(timeout = TAKE_TIMEOUT) {
            while (taken < delivered) delay(duration = POLL_INTERVAL)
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
