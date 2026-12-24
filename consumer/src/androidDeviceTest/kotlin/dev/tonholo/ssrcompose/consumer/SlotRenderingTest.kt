package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SECTION_COMPONENT
import dev.tonholo.ssrcompose.consumer.testing.SECTION_ID
import dev.tonholo.ssrcompose.consumer.testing.SECTION_SLOT
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import org.junit.Rule
import org.junit.Test

private const val CARD = "Card"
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
private const val TEXT_WIDTH_DP = 70f
private const val TEXT_HEIGHT_DP = 20f
private val SECTION_PADDING = 5.dp
private val CARD_PADDING = 3.dp

// 10 (section) + 5 (section padding) + 0 (card) + 3 (card padding) + 2 (text)
private val EXPECTED_LEFT = 20.dp

// 10 (section) + 5 (section padding) + 20 (card) + 3 (card padding) + 4 (text)
private val EXPECTED_TOP = 42.dp

private val INNER_TEXT_NODE = DocumentNode.Text(
    id = TEXT_ID,
    x = TEXT_X_DP,
    y = TEXT_Y_DP,
    width = TEXT_WIDTH_DP,
    height = TEXT_HEIGHT_DP,
    text = INNER_TEXT,
    style = plainStyle(),
)

private fun DocumentNode.Component.holding(side: Float, node: DocumentNode) =
    copy(slots = mapOf(SECTION_SLOT to SlotContent(width = side, height = side, nodes = listOf(node))))

private val CARD_NODE = componentNode(id = CARD_ID, name = CARD)
    .copy(y = CARD_Y_DP, width = CARD_SIDE_DP, height = CARD_SIDE_DP, maxWidth = CARD_SIDE_DP)
    .holding(side = CARD_SLOT_SIDE_DP, node = INNER_TEXT_NODE)

private val SECTION_NODE = componentNode(id = SECTION_ID, name = SECTION_COMPONENT)
    .copy(
        x = SECTION_X_DP,
        y = SECTION_Y_DP,
        width = SECTION_SIDE_DP,
        height = SECTION_SIDE_DP,
        maxWidth = SECTION_SIDE_DP,
    )
    .holding(side = SECTION_SLOT_SIDE_DP, node = CARD_NODE)

private fun ComponentBindings.Builder.bindPaddedSlot(name: String, padding: Dp) {
    bind(name = name) { placed ->
        Box(modifier = Modifier.padding(all = padding)) { placed.slot(name = SECTION_SLOT)() }
    }
}

class SlotRenderingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_component_with_a_slot_inside_a_slot__when_shown__then_the_inner_text_is_inside_both() {
        // Arrange
        val connection = FakeConnection(document = documentOf(SECTION_NODE))
        val bindings = ComponentBindings {
            bindPaddedSlot(name = SECTION_COMPONENT, padding = SECTION_PADDING)
            bindPaddedSlot(name = CARD, padding = CARD_PADDING)
        }

        // Act
        composeRule.showSsrScreen(connection = connection, bindings = bindings)
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            composeRule.onNodeWithText(text = INNER_TEXT).isDisplayed()
        }
        val bounds = composeRule.onNodeWithText(text = INNER_TEXT).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = EXPECTED_LEFT, actual = bounds.left)
        assertDpEquals(expected = EXPECTED_TOP, actual = bounds.top)
    }
}
