package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SHOWN_TEXT = "Tap below"
private const val BOX_ID = 9
private const val CARD_ID = 8
private const val CARD = "Card"
private const val SLOT = "content"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 50f
private const val BOX_TOP_DP = 100f
private val ACTION = ActionId(value = "c1")
private val SENT = listOf(ConsumerMessage.Trigger(action = ACTION, arguments = emptyList()))

private fun clickableBox(y: Float) = DocumentNode.Box(
    id = BOX_ID,
    x = 0f,
    y = y,
    width = WIDTH_DP,
    height = HEIGHT_DP,
    click = Click.Remote(action = ACTION),
)

private val label = textBox(text = SHOWN_TEXT, width = WIDTH_DP, height = HEIGHT_DP)

class SsrScreenRemoteClickTest {
    @Test
    fun `given a shown screen with a remote click, when the user taps it, then the Trigger is sent`() {
        // Arrange
        val box = clickableBox(y = BOX_TOP_DP)

        // Act
        val sent = triggersSentByATapOn(boxTop = BOX_TOP_DP, nodes = listOf(label, box))

        // Assert
        assertEquals(expected = SENT, actual = sent)
    }

    @Test
    fun `given a remote click in the slot of an app component, when the user taps it, then the Trigger is sent`() {
        // Arrange
        val slot = SlotContent(width = WIDTH_DP, height = HEIGHT_DP, nodes = listOf(clickableBox(y = 0f)))
        val card = componentNode(id = CARD_ID, name = CARD)
            .copy(y = BOX_TOP_DP, width = WIDTH_DP, height = HEIGHT_DP, slots = mapOf(SLOT to slot))
        val bindings = ComponentBindings { bind(name = CARD) { placed -> placed.slot(name = SLOT)() } }

        // Act
        val sent = triggersSentByATapOn(boxTop = BOX_TOP_DP, nodes = listOf(label, card), bindings = bindings)

        // Assert
        assertEquals(expected = SENT, actual = sent)
    }
}

private fun triggersSentByATapOn(
    boxTop: Float,
    nodes: List<DocumentNode>,
    bindings: ComponentBindings = ComponentBindings {},
): List<ConsumerMessage.Trigger> {
    val connection = FakeConnection()
    connection.deliver(message = ACCEPTED)
    val content = documentOf(*nodes.toTypedArray())
    connection.deliver(
        message = ProducerMessage.Screen(screen = SCREEN, revision = 1L, pending = false, content = content),
    )
    runSsrScreen(connection = connection, bindings = bindings) { scene ->
        scene.awaitText(text = SHOWN_TEXT)
        scene.tap(position = Offset(x = WIDTH_DP / 2, y = boxTop + HEIGHT_DP / 2))
        scene.renderUntil { connection.triggers().isNotEmpty() }
    }
    return connection.triggers()
}

private fun FakeConnection.triggers() = messagesAfterIntroduction().filterIsInstance<ConsumerMessage.Trigger>()

private fun ImageComposeScene.tap(position: Offset) {
    sendPointerEvent(eventType = PointerEventType.Press, position = position)
    sendPointerEvent(eventType = PointerEventType.Release, position = position)
}
