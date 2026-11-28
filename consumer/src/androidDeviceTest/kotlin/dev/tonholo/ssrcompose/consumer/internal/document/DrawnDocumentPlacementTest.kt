package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.EXAMPLE_1_CARD_X
import dev.tonholo.ssrcompose.consumer.testing.EXAMPLE_1_CARD_Y
import dev.tonholo.ssrcompose.consumer.testing.assertExampleOneTextsAtTheirBoxes
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.exampleOne
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.rootColorAt
import dev.tonholo.ssrcompose.consumer.testing.rootPixels
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val EXAMPLE_1_CARD_WIDTH = 379.4f
private const val EXAMPLE_1_CARD_HEIGHT = 96f
private val EXAMPLE_1_CARD_BACKGROUND = Color(color = 0xFF6200EE)

private const val HALF = 2f
private const val OUTSIDE_THE_CARD_DP = 8f
private const val INSIDE_THE_ROUNDED_CORNER_DP = 1f

private const val HOLDER_ID = 2
private const val PAST_EDGE_ID = 3
private const val HOLDER_X = 100f
private const val HOLDER_Y = 100f
private const val HOLDER_SIDE = 50f
private const val PAST_EDGE_TEXT = "Left of its box"
private const val PAST_EDGE_X = -30f
private const val PAST_EDGE_Y = -20f
private const val PAST_EDGE_WIDTH = 80f
private const val PAST_EDGE_HEIGHT = 20f
private const val EMPTY_SPOT_DP = 10f

class DrawnDocumentPlacementTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_r20_example_1_and_no_bindings__when_drawn__then_each_text_is_at_its_box() {
        // Arrange
        val document = exampleOne

        // Act
        composeRule.setContent { DrawnTestDocument(document = document) }

        // Assert
        composeRule.assertExampleOneTextsAtTheirBoxes()
    }

    @Test
    fun given_r20_example_1_and_no_bindings__when_drawn__then_the_card_fills_its_rounded_box_only() {
        // Arrange
        val document = exampleOne

        // Act
        composeRule.setContent { DrawnTestDocument(document = document) }
        val pixels = composeRule.rootPixels()

        // Assert
        val center = composeRule.rootColorAt(
            pixels = pixels,
            xDp = EXAMPLE_1_CARD_X + EXAMPLE_1_CARD_WIDTH / HALF,
            yDp = EXAMPLE_1_CARD_Y + EXAMPLE_1_CARD_HEIGHT / HALF,
        )
        val leftOfCard = composeRule.rootColorAt(
            pixels = pixels,
            xDp = EXAMPLE_1_CARD_X - OUTSIDE_THE_CARD_DP,
            yDp = EXAMPLE_1_CARD_Y + EXAMPLE_1_CARD_HEIGHT / HALF,
        )
        val roundedCorner = composeRule.rootColorAt(
            pixels = pixels,
            xDp = EXAMPLE_1_CARD_X + INSIDE_THE_ROUNDED_CORNER_DP,
            yDp = EXAMPLE_1_CARD_Y + INSIDE_THE_ROUNDED_CORNER_DP,
        )
        assertEquals(expected = EXAMPLE_1_CARD_BACKGROUND, actual = center)
        assertNotEquals(illegal = EXAMPLE_1_CARD_BACKGROUND, actual = leftOfCard)
        assertNotEquals(illegal = EXAMPLE_1_CARD_BACKGROUND, actual = roundedCorner)
    }

    @Test
    fun given_a_text_placed_past_its_box_top_left_edge__when_drawn__then_it_draws_where_sent() {
        // Arrange
        val pastEdge = DocumentNode.Text(
            id = PAST_EDGE_ID,
            x = PAST_EDGE_X,
            y = PAST_EDGE_Y,
            width = PAST_EDGE_WIDTH,
            height = PAST_EDGE_HEIGHT,
            text = PAST_EDGE_TEXT,
            style = plainStyle(),
        )
        val holder = DocumentNode.Box(
            id = HOLDER_ID,
            x = HOLDER_X,
            y = HOLDER_Y,
            width = HOLDER_SIDE,
            height = HOLDER_SIDE,
            children = listOf(pastEdge),
        )

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(holder)) }
        val unclipped = composeRule.onNodeWithText(text = PAST_EDGE_TEXT).getUnclippedBoundsInRoot()
        val visible = composeRule.onNodeWithText(text = PAST_EDGE_TEXT).getBoundsInRoot()
        val pixels = composeRule.rootPixels()

        // Assert
        assertDpEquals(expected = (HOLDER_X + PAST_EDGE_X).dp, actual = unclipped.left)
        assertDpEquals(expected = (HOLDER_Y + PAST_EDGE_Y).dp, actual = unclipped.top)
        assertDpEquals(expected = (HOLDER_X + PAST_EDGE_X).dp, actual = visible.left)
        assertDpEquals(expected = (HOLDER_Y + PAST_EDGE_Y).dp, actual = visible.top)
        assertTrue(
            actual = composeRule.drawsAboveTheHolder(pixels = pixels),
            message = "no pixel of the text is drawn above the top edge of its holder",
        )
    }
}

private fun ComposeContentTestRule.drawsAboveTheHolder(pixels: PixelMap): Boolean {
    val background = rootColorAt(pixels = pixels, xDp = EMPTY_SPOT_DP, yDp = EMPTY_SPOT_DP)
    val left = pixelOf(dp = HOLDER_X + PAST_EDGE_X)
    val columns = left until left + pixelOf(dp = PAST_EDGE_WIDTH)
    val rows = pixelOf(dp = HOLDER_Y + PAST_EDGE_Y) until pixelOf(dp = HOLDER_Y)
    return rows.any { y -> columns.any { x -> pixels[x, y] != background } }
}

private fun ComposeContentTestRule.pixelOf(dp: Float): Int = (dp * density.density).roundToInt()
