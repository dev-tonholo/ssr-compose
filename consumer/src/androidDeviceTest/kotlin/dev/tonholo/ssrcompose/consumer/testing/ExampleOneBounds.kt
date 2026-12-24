package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width

const val EXAMPLE_1_CARD_X = 16f
const val EXAMPLE_1_CARD_Y = 16f
const val EXAMPLE_1_FOOTER = "Served by the producer"

private const val EXAMPLE_1_CARD_TEXT = "Tapped 2 times"
private const val EXAMPLE_1_CARD_TEXT_X = 16f
private const val EXAMPLE_1_CARD_TEXT_Y = 16f
private const val EXAMPLE_1_CARD_TEXT_WIDTH = 200f
private const val EXAMPLE_1_CARD_TEXT_HEIGHT = 24f
private const val EXAMPLE_1_FOOTER_X = 16f
private const val EXAMPLE_1_FOOTER_Y = 128f
private const val EXAMPLE_1_FOOTER_WIDTH = 379.4f
private const val EXAMPLE_1_FOOTER_HEIGHT = 40f

fun ComposeContentTestRule.assertExampleOneTextsAtTheirBoxes() {
    val cardText = onNodeWithText(text = EXAMPLE_1_CARD_TEXT, useUnmergedTree = true).getUnclippedBoundsInRoot()
    val footer = onNodeWithText(text = EXAMPLE_1_FOOTER, useUnmergedTree = true).getUnclippedBoundsInRoot()
    assertDpEquals(expected = (EXAMPLE_1_CARD_X + EXAMPLE_1_CARD_TEXT_X).dp, actual = cardText.left)
    assertDpEquals(expected = (EXAMPLE_1_CARD_Y + EXAMPLE_1_CARD_TEXT_Y).dp, actual = cardText.top)
    assertDpEquals(expected = EXAMPLE_1_CARD_TEXT_WIDTH.dp, actual = cardText.width)
    assertDpEquals(expected = EXAMPLE_1_CARD_TEXT_HEIGHT.dp, actual = cardText.height)
    assertDpEquals(expected = EXAMPLE_1_FOOTER_X.dp, actual = footer.left)
    assertDpEquals(expected = EXAMPLE_1_FOOTER_Y.dp, actual = footer.top)
    assertDpEquals(expected = EXAMPLE_1_FOOTER_WIDTH.dp, actual = footer.width)
    assertDpEquals(expected = EXAMPLE_1_FOOTER_HEIGHT.dp, actual = footer.height)
}
