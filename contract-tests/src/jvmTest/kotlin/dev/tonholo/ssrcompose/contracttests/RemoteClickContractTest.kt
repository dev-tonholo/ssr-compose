package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private const val CLICK_LABEL = "Add one"
private const val SERVED_TEXT = "Served by the producer"
private const val CARD_ARGB = 0xFF6200EEu
private const val DISCARDED_TAPS = 10
private const val LAMBDA_FAILURE = "the server's lambda failed"

class RemoteClickContractTest {
    @Test
    fun `given example 1 on a real pair, when its card is tapped, then the consumer shows one more tap`() = runTest {
        // Arrange
        val producer = producer { CounterScreen() }

        withSession(producer = producer) { session ->
            val shown = session.awaitShown()
            val click = assertIs<Click.Remote>(value = shown.card().click)
            assertEquals(expected = CLICK_LABEL, actual = click.label)
            assertEquals(expected = NodeRole.Button, actual = click.role)
            assertEquals(expected = tappedText(taps = 0), actual = shown.cardText())

            // Act
            val tapped = session.tapAndAwait(shown = shown)

            // Assert
            assertEquals(expected = tappedText(taps = 1), actual = tapped.cardText())
        }
    }

    @Test
    fun `given a shown screen, when its card is tapped twice with each screen handled, then it shows two more`() =
        runTest {
            // Arrange
            val producer = producer { CounterScreen() }

            withSession(producer = producer) { session ->
                val shown = session.awaitShown()

                // Act
                val once = session.tapAndAwait(shown = shown)
                val twice = session.tapAndAwait(shown = once)

                // Assert
                assertEquals(expected = tappedText(taps = 2), actual = twice.cardText())
            }
        }

    @Test
    fun `given a lambda that throws, when tapped, then nothing changes and the next good tap still works`() = runTest {
        // Arrange
        val producer = producer { FailingOnceScreen() }

        withSession(producer = producer) { session ->
            val shown = session.awaitShown()
            session.reportHandled(revision = shown.revision, shown = true)

            coroutineScope {
                val event = nextEvent(producer = producer)

                // Act
                session.trigger(action = shown.action())

                // Assert
                val failed = assertIs<ProducerEvent.ActionFailed>(value = event.await())
                assertEquals(expected = shown.action(), actual = failed.action)
                assertEquals(expected = LAMBDA_FAILURE, actual = failed.cause.message)
            }
            session.trigger(action = shown.action())
            val next = session.awaitShownAfter(revision = shown.revision)
            assertEquals(expected = tappedText(taps = 1), actual = next.cardText())
        }
    }

    @Test
    fun `given a click that replaced its node, when the old action is triggered, then it is ignored`() = runTest {
        // Arrange
        val producer = producer { ReplacedCardScreen() }

        withSession(producer = producer) { session ->
            val shown = session.awaitShown()
            val replaced = session.tapAndAwait(shown = shown)
            assertNotEquals(illegal = shown.action(), actual = replaced.action())
            session.reportHandled(revision = replaced.revision, shown = true)

            coroutineScope {
                val event = nextEvent(producer = producer)

                // Act
                session.trigger(action = shown.action())
                session.trigger(action = replaced.action())

                // Assert
                assertEquals(
                    expected = ProducerEvent.TriggerIgnored(action = shown.action(), screen = HOME),
                    actual = event.await(),
                )
            }
            val next = session.awaitShownAfter(revision = replaced.revision)
            assertEquals(expected = tappedText(taps = 2), actual = next.cardText())
        }
    }
}

/** The next event of [producer] that is not about the speed of the machine. */
private fun CoroutineScope.nextEvent(producer: Producer): Deferred<ProducerEvent> =
    async(start = CoroutineStart.UNDISPATCHED) {
        producer.events.first { event -> event !is ProducerEvent.SceneThreadHeld }
    }

private suspend fun ConsumerSession.tapAndAwait(shown: SessionState.Showing): SessionState.Showing {
    reportHandled(revision = shown.revision, shown = true)
    trigger(action = shown.action())
    return awaitShownAfter(revision = shown.revision)
}

private fun SessionState.Showing.card(): DocumentNode.Box =
    document.root.children.filterIsInstance<DocumentNode.Box>().single { box -> box.click != null }

private fun SessionState.Showing.action() = assertIs<Click.Remote>(value = card().click).action

private fun SessionState.Showing.cardText(): String =
    assertIs<DocumentNode.Text>(value = card().children.single()).text

private fun tappedText(taps: Int) = "Tapped $taps times"

@Composable
private fun CounterScreen() {
    var taps by remember { mutableIntStateOf(value = 0) }
    Column {
        Card(taps = taps) { taps++ }
        ServedText(text = SERVED_TEXT)
    }
}

@Composable
private fun FailingOnceScreen() {
    var taps by remember { mutableIntStateOf(value = 0) }
    val failures = remember { ArrayDeque(elements = listOf(LAMBDA_FAILURE)) }
    Card(taps = taps) {
        failures.removeFirstOrNull()?.let { failure ->
            taps += DISCARDED_TAPS
            error(message = failure)
        }
        taps++
    }
}

@Composable
private fun ReplacedCardScreen() {
    var taps by remember { mutableIntStateOf(value = 0) }
    key(taps) {
        Card(taps = taps) { taps++ }
    }
}

@Composable
private fun Card(taps: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(color = Color(color = CARD_ARGB.toInt()))
            .clickable(onClickLabel = CLICK_LABEL, role = Role.Button, onClick = onClick),
    ) {
        ServedText(text = tappedText(taps = taps))
    }
}

@Composable
private fun ServedText(text: String) {
    ScaledBasicText(text = text, style = TextStyle(fontFamily = LocalConsumer.current.fonts.default))
}
