package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.FIRST_SLOT_DP
import dev.tonholo.ssrcompose.consumer.testing.SECOND_SLOT_DP
import dev.tonholo.ssrcompose.consumer.testing.SlotCard
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val REVISION = 1L
private const val CARD_ID = 2
private const val CARD = "Card"
private const val FIRST_SLOT = "first"
private const val SECOND_SLOT = "second"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val GROWN_HEIGHT_DP = 60f

class SsrScreenForgottenSlotTest {
    @Test
    fun `given a held card that drops a slot after a write, when it is measured again, then the slot is omitted`() {
        // Arrange
        val card: @Composable (PlacedComponentScope, Boolean) -> Unit = { placed, written ->
            SlotCard(
                slots = listOf(placed.slot(name = FIRST_SLOT), placed.slot(name = SECOND_SLOT)),
                measured = if (written) 1 else 0,
            )
        }

        // Act
        val messages = messagesForHeldCard(card = card)

        // Assert
        assertEquals(
            expected = answersWith(height = HEIGHT_DP, slot = SECOND_SLOT, slotWidth = SECOND_SLOT_DP),
            actual = messages,
        )
    }

    @Test
    fun `given a held card that grows around the same slot, when it is measured again, then the slot is sent`() {
        // Arrange
        val card: @Composable (PlacedComponentScope, Boolean) -> Unit = { placed, written ->
            SlotCard(
                slots = listOf(placed.slot(name = FIRST_SLOT)),
                measured = 0,
                height = if (written) GROWN_HEIGHT_DP else HEIGHT_DP,
            )
        }

        // Act
        val messages = messagesForHeldCard(card = card)

        // Assert
        assertEquals(
            expected = answersWith(height = GROWN_HEIGHT_DP, slot = FIRST_SLOT, slotWidth = FIRST_SLOT_DP),
            actual = messages,
        )
    }
}

/** False in the first composition and true from the write that follows it, which [onWritten] hears of. */
@Composable
private fun rememberStartWrite(onWritten: () -> Unit): Boolean {
    var written by remember { mutableStateOf(value = false) }
    LaunchedEffect(Unit) {
        written = true
        onWritten()
    }
    return written
}

/**
 * Holds [card] while the layout around the screen does not measure, and lets the layout return after the card wrote
 * its state, so that the layout takes the measure that follows. Returns what the server gets for the document.
 */
private fun messagesForHeldCard(card: @Composable (PlacedComponentScope, Boolean) -> Unit): List<ConsumerMessage> {
    val connection = FakeConnection()
    val host = GoneHost()
    var hasWritten = false
    val bindings = ComponentBindings {
        bind(name = CARD) { placed -> card(placed, rememberStartWrite { hasWritten = true }) }
    }
    connection.deliver(message = ACCEPTED)
    runSsrScreen(connection = connection, bindings = bindings, host = host::Host) { scene ->
        scene.render().close()
        host.measures = false
        scene.render().close()
        connection.deliver(message = heldCardScreen())
        assertTrue(actual = awaitControlled(scene = scene) { hasWritten })
        host.measures = true
        scene.renderUntil { connection.messagesAfterIntroduction().any { it is ConsumerMessage.ScreenApplied } }
    }
    return connection.messagesAfterIntroduction().filterNot { it is ConsumerMessage.OpenScreen }
}

private fun heldCardScreen(): ProducerMessage.Screen {
    val slot = SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList())
    val card = componentNode(id = CARD_ID, name = CARD).copy(
        width = WIDTH_DP,
        height = HEIGHT_DP,
        measured = false,
        slots = mapOf(FIRST_SLOT to slot, SECOND_SLOT to slot),
    )
    return ProducerMessage.Screen(screen = SCREEN, revision = REVISION, pending = true, content = documentOf(card))
}

private fun answersWith(height: Float, slot: String, slotWidth: Float): List<ConsumerMessage> {
    val space = SlotSpace(minWidth = 0f, maxWidth = slotWidth, minHeight = 0f, maxHeight = null)
    val card = Measurement(id = CARD_ID, width = WIDTH_DP, height = height, slots = mapOf(slot to space))
    return listOf(
        ConsumerMessage.ComponentMeasured(revision = REVISION, components = listOf(card)),
        ConsumerMessage.ScreenApplied(revision = REVISION, shown = false),
    )
}
