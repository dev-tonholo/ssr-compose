package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.background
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.FIRST_SLOT_DP
import dev.tonholo.ssrcompose.consumer.testing.SECOND_SLOT_DP
import dev.tonholo.ssrcompose.consumer.testing.SlotCard
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val FOURTH_REVISION = 4L
private const val OTHER_CARD_ID = 4
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val CARD = "Card"
private const val TALL = "Tall"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val LABEL = "label"
private const val FIRST_SLOT = "first"
private const val SECOND_SLOT = "second"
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
        var measuredWhileGone = false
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
            measuredWhileGone = scene.renderUntil { connection.measured().isNotEmpty() }
            scene.settle()
            answeredWhileGone = connection.applied().any { it.revision == SECOND_REVISION }
            host.measures = true
            shown = scene.awaitText(text = CARD_TEXT) &&
                scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        assertTrue(actual = measuredWhileGone)
        assertFalse(actual = answeredWhileGone)
        assertTrue(actual = shown)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = connection.applied().last(),
        )
    }

    @Test
    fun `given a rejected document and a gone host, when a matching one replaces it, then it is not rejected`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) }
            bind(TALL) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp)) }
        }

        // Act
        var measuredWhileGone = false
        runSsrScreen(connection = connection, bindings = bindings, host = host::Host) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection, name = TALL)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            deliverPendingCard(connection = connection, revision = THIRD_REVISION, id = OTHER_CARD_ID)
            measuredWhileGone = scene.renderUntil { connection.measured().any { it.id == OTHER_CARD_ID } }
            scene.settle()
            host.measures = true
            scene.awaitApplied(connection = connection, revision = THIRD_REVISION)
        }

        // Assert
        assertTrue(actual = measuredWhileGone)
        assertEquals(
            expected = listOf(ConsumerMessage.ScreenApplied(revision = THIRD_REVISION, shown = true)),
            actual = connection.applied().filter { applied -> applied.revision == THIRD_REVISION },
        )
    }

    @Test
    fun `given a gone host, when an effect changes only a colour, then its size is sent and it shows later`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
                var color by remember { mutableStateOf(value = Color.Red) }
                LaunchedEffect(Unit) { color = Color.Blue }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp).background(color = color))
            }
        }

        // Act
        var answeredWhileGone = true
        var sentWhileGone = emptyList<Measurement>()
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection)
            scene.renderUntil { connection.measured().isNotEmpty() }
            scene.settle()
            sentWhileGone = connection.measured()
            answeredWhileGone = connection.applied().any { it.revision == SECOND_REVISION }
            host.measures = true
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
        }

        // Assert
        val size = Measurement(id = CARD_ID, width = WIDTH_DP, height = HEIGHT_DP)
        assertEquals(expected = listOf(size), actual = sentWhileGone)
        assertFalse(actual = answeredWhileGone)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = connection.applied().last(),
        )
    }

    @Test
    fun `given a hidden host and dropped sizes, when a colour changes, then the size is sent and not rejected`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
                var color by remember { mutableStateOf(value = Color.Red) }
                LaunchedEffect(Unit) { color = Color.Blue }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp).background(color = color))
            }
        }

        // Act
        var sent = emptyList<Measurement>()
        var answers = emptyList<ConsumerMessage.ScreenApplied>()
        runSsrScreen(
            connection = connection,
            bindings = bindings,
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            connection.deliver(
                message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
            )
            deliverPendingCard(connection = connection)
            scene.renderUntil { connection.measured().isNotEmpty() }
            scene.settle()
            sent = connection.measured()
            answers = connection.applied().filter { applied -> applied.revision == SECOND_REVISION }
        }

        // Assert
        assertEquals(expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = HEIGHT_DP)), actual = sent)
        assertEquals(expected = emptyList(), actual = answers)
    }

    @Test
    fun `given a gone host, when a component grows as it is laid out, then the first size sent is the new one`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings {
            bind(CARD) {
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
            host = host::Host,
        ) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            deliverPendingCard(connection = connection)
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.settle()
        }

        // Assert
        val first = connection.messagesAfterIntroduction().first { message ->
            message is ConsumerMessage.ComponentMeasured ||
                message == ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false)
        }
        assertEquals(
            expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = GROWN_HEIGHT_DP)),
            actual = (first as? ConsumerMessage.ComponentMeasured)?.components,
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
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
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

    @Test
    fun `given a gone host, when documents replace each other, then each is measured and state is kept`() {
        // Arrange
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        var created = 0
        var starts = 0
        var disposed = 0
        var passes = 0
        val bindings = ComponentBindings {
            bind(CARD) {
                remember { created++ }
                LaunchedEffect(Unit) { starts++ }
                DisposableEffect(Unit) { onDispose { disposed++ } }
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
        val measuredRevisions = mutableListOf<Long>()
        var lives = emptyList<Int>()
        runSsrScreen(connection = connection, bindings = bindings, host = host::Host) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            listOf(SECOND_REVISION, THIRD_REVISION, FOURTH_REVISION).forEach { revision ->
                passes = 0
                deliverPendingCard(connection = connection, revision = revision)
                scene.awaitApplied(connection = connection, revision = revision)
                scene.settle()
                if (passes > 0) measuredRevisions += revision
            }
            lives = listOf(created, starts, disposed)
        }

        // Assert
        assertEquals(expected = listOf(SECOND_REVISION, THIRD_REVISION, FOURTH_REVISION), actual = measuredRevisions)
        assertEquals(expected = listOf(1, 1, 0), actual = lives)
        assertEquals(
            expected = listOf(SECOND_REVISION, THIRD_REVISION, FOURTH_REVISION)
                .map { revision -> ConsumerMessage.ScreenApplied(revision = revision, shown = false) },
            actual = connection.applied().drop(n = 1),
        )
    }

    @Test
    fun `given a held card, when a value moves its measure to another slot, then only that slot is reported first`() {
        // Arrange
        val card: @Composable (PlacedComponentScope) -> Unit = { placed ->
            SlotCard(
                slots = listOf(placed.slot(name = FIRST_SLOT), placed.slot(name = SECOND_SLOT)),
                measured = if (placed.text(name = LABEL) == SECOND_SLOT) 1 else 0,
            )
        }

        // Act
        val messages = messagesForSecondHeldCard(card = card)

        // Assert
        assertEquals(expected = heldCardAnswers(slot = SECOND_SLOT, slotWidth = SECOND_SLOT_DP), actual = messages)
    }

    @Test
    fun `given a held card, when a value changes and its measured slot stays, then that slot is reported again`() {
        // Arrange
        val card: @Composable (PlacedComponentScope) -> Unit = { placed ->
            SlotCard(slots = listOf(placed.slot(name = FIRST_SLOT), placed.slot(name = SECOND_SLOT)), measured = 0)
        }

        // Act
        val messages = messagesForSecondHeldCard(card = card)

        // Assert
        assertEquals(expected = heldCardAnswers(slot = FIRST_SLOT, slotWidth = FIRST_SLOT_DP), actual = messages)
    }

    private suspend fun ImageComposeScene.settle() {
        repeat(times = SETTLE_FRAMES) {
            render().close()
            delay(duration = POLL_INTERVAL)
        }
    }

    /** What the server gets for a card that replaces one that a gone host holds, with another value. */
    private fun messagesForSecondHeldCard(card: @Composable (PlacedComponentScope) -> Unit): List<ConsumerMessage> {
        val connection = FakeConnection()
        val host = GoneHost()
        deliverShownText(connection = connection)
        val bindings = ComponentBindings { bind(name = CARD) { placed -> card(placed) } }
        runSsrScreen(connection = connection, bindings = bindings, host = host::Host) { scene ->
            scene.awaitShownAndAnswered(connection = connection)
            host.measures = false
            scene.render().close()
            listOf(SECOND_REVISION to FIRST_SLOT, THIRD_REVISION to SECOND_SLOT).forEach { [revision, label] ->
                connection.deliver(message = heldSlotCard(revision = revision, label = label))
                scene.awaitApplied(connection = connection, revision = revision)
                scene.settle()
            }
        }
        return connection.messagesAfterIntroduction().filter { message ->
            (message as? ConsumerMessage.ComponentMeasured)?.revision == THIRD_REVISION ||
                (message as? ConsumerMessage.ScreenApplied)?.revision == THIRD_REVISION
        }
    }

    private fun heldSlotCard(revision: Long, label: String): ProducerMessage.Screen {
        val slot = SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList())
        val card = componentNode(id = CARD_ID, name = CARD, values = mapOf(LABEL to DataValue.Text(value = label)))
            .copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = false,
                slots = mapOf(FIRST_SLOT to slot, SECOND_SLOT to slot),
            )
        return ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = true, content = documentOf(card))
    }

    private fun heldCardAnswers(slot: String, slotWidth: Float): List<ConsumerMessage> {
        val space = SlotSpace(minWidth = 0f, maxWidth = slotWidth, minHeight = 0f, maxHeight = null)
        val card = Measurement(id = CARD_ID, width = WIDTH_DP, height = HEIGHT_DP, slots = mapOf(slot to space))
        return listOf(
            ConsumerMessage.ComponentMeasured(revision = THIRD_REVISION, components = listOf(card)),
            ConsumerMessage.ScreenApplied(revision = THIRD_REVISION, shown = false),
        )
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
        name: String = CARD,
    ) {
        val card = componentNode(id = id, name = name).copy(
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
internal class GoneHost {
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
