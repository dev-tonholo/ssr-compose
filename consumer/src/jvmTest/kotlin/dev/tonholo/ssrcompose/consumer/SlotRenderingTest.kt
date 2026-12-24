package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val REVISION = 1L
private const val SECTION = "Section"
private const val CARD = "Card"
private const val SLOT = "content"
private const val SECTION_ID = 2
private const val CARD_ID = 3
private const val TEXT_ID = 4
private const val INNER_TEXT = "Inner text"
private const val SECTION_X_DP = 10f
private const val SECTION_Y_DP = 10f
private const val SECTION_SIDE_DP = 200f
private const val SECTION_SLOT_SIDE_DP = 150f
private const val CARD_Y_DP = 20f
private const val CARD_SIDE_DP = 100f
private const val CARD_SLOT_SIDE_DP = 80f
private const val TEXT_X_DP = 2f
private const val TEXT_Y_DP = 4f
private val SECTION_PADDING = 5.dp
private val CARD_PADDING = 3.dp

// 10 (section) + 5 (section padding) + 0 (card) + 3 (card padding) + 2 (text)
private const val EXPECTED_LEFT_PX = 20f

// 10 (section) + 5 (section padding) + 20 (card) + 3 (card padding) + 4 (text)
private const val EXPECTED_TOP_PX = 42f

private fun DocumentNode.Component.holding(side: Float, node: DocumentNode) =
    copy(slots = mapOf(SLOT to SlotContent(width = side, height = side, nodes = listOf(node))))

private val CARD_NODE = componentNode(id = CARD_ID, name = CARD)
    .copy(y = CARD_Y_DP, width = CARD_SIDE_DP, height = CARD_SIDE_DP, maxWidth = CARD_SIDE_DP)
    .holding(
        side = CARD_SLOT_SIDE_DP,
        node = textNode(id = TEXT_ID, family = null, text = INNER_TEXT).copy(x = TEXT_X_DP, y = TEXT_Y_DP),
    )

private val SECTION_NODE = componentNode(id = SECTION_ID, name = SECTION)
    .copy(
        x = SECTION_X_DP,
        y = SECTION_Y_DP,
        width = SECTION_SIDE_DP,
        height = SECTION_SIDE_DP,
        maxWidth = SECTION_SIDE_DP,
    )
    .holding(side = SECTION_SLOT_SIDE_DP, node = CARD_NODE)

private fun ComponentBindings.Builder.bindPaddedSlot(name: String, padding: Dp) {
    bind(name = name) { placed -> Box(modifier = Modifier.padding(all = padding)) { placed.slot(name = SLOT)() } }
}

private fun paddedSlotBindings() = ComponentBindings {
    bindPaddedSlot(name = SECTION, padding = SECTION_PADDING)
    bindPaddedSlot(name = CARD, padding = CARD_PADDING)
}

class SlotRenderingTest {
    @Test
    fun `given a component with a slot inside a slot, when shown, then the inner text is inside both`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = REVISION,
                pending = false,
                content = documentOf(SECTION_NODE),
            ),
        )

        // Act
        var position: Pair<Float, Float>? = null
        runSsrScreen(connection = connection, bindings = paddedSlotBindings()) { scene ->
            if (scene.awaitText(text = INNER_TEXT)) {
                val bounds = scene.textNode(text = INNER_TEXT).boundsInRoot
                position = bounds.left to bounds.top
            }
        }

        // Assert
        assertEquals(expected = EXPECTED_LEFT_PX to EXPECTED_TOP_PX, actual = position)
    }
}
