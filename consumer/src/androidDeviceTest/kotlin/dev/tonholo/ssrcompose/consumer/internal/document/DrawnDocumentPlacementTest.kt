package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.rootColorAt
import dev.tonholo.ssrcompose.consumer.testing.rootPixels
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test

// language=json
private const val R20_EXAMPLE_1_CONTENT = """{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Box","id":3,"x":16.0,"y":16.0,"width":379.4,"height":96.0,"decoration":{"background":"#FF6200EE","shape":{"type":"Rounded","topStart":12.0,"topEnd":12.0,"bottomEnd":12.0,"bottomStart":12.0}},"click":{"type":"Remote","action":"a1","label":"Add one","role":"Button"},"children":[
    {"type":"Text","id":4,"x":16.0,"y":16.0,"width":200.0,"height":24.0,"text":"Tapped 2 times","style":{"size":16.0,"weight":500,"color":"#FFFFFFFF"}}
  ]},
  {"type":"Text","id":5,"x":16.0,"y":128.0,"width":379.4,"height":40.0,"text":"Served by the producer","style":{"size":14.0,"weight":400,"color":"#DE000000"},"maxLines":2,"overflow":"Ellipsis"}
]}}"""

private const val EXAMPLE_1_CARD_X = 16f
private const val EXAMPLE_1_CARD_Y = 16f
private const val EXAMPLE_1_CARD_WIDTH = 379.4f
private const val EXAMPLE_1_CARD_HEIGHT = 96f
private const val EXAMPLE_1_CARD_TEXT = "Tapped 2 times"
private const val EXAMPLE_1_CARD_TEXT_X = 16f
private const val EXAMPLE_1_CARD_TEXT_Y = 16f
private const val EXAMPLE_1_CARD_TEXT_WIDTH = 200f
private const val EXAMPLE_1_CARD_TEXT_HEIGHT = 24f
private const val EXAMPLE_1_FOOTER = "Served by the producer"
private const val EXAMPLE_1_FOOTER_X = 16f
private const val EXAMPLE_1_FOOTER_Y = 128f
private const val EXAMPLE_1_FOOTER_WIDTH = 379.4f
private const val EXAMPLE_1_FOOTER_HEIGHT = 40f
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

private val exampleOne: ScreenDocument =
    Json.decodeFromString(deserializer = ScreenDocument.serializer(), string = R20_EXAMPLE_1_CONTENT)

class DrawnDocumentPlacementTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_r20_example_1_and_no_bindings__when_drawn__then_each_text_is_at_its_box() {
        // Arrange
        val document = exampleOne

        // Act
        composeRule.setContent { DrawnTestDocument(document = document) }
        val cardText = composeRule.onNodeWithText(text = EXAMPLE_1_CARD_TEXT).getUnclippedBoundsInRoot()
        val footer = composeRule.onNodeWithText(text = EXAMPLE_1_FOOTER).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = (EXAMPLE_1_CARD_X + EXAMPLE_1_CARD_TEXT_X).dp, actual = cardText.left)
        assertDpEquals(expected = (EXAMPLE_1_CARD_Y + EXAMPLE_1_CARD_TEXT_Y).dp, actual = cardText.top)
        assertDpEquals(expected = EXAMPLE_1_CARD_TEXT_WIDTH.dp, actual = cardText.width)
        assertDpEquals(expected = EXAMPLE_1_CARD_TEXT_HEIGHT.dp, actual = cardText.height)
        assertDpEquals(expected = EXAMPLE_1_FOOTER_X.dp, actual = footer.left)
        assertDpEquals(expected = EXAMPLE_1_FOOTER_Y.dp, actual = footer.top)
        assertDpEquals(expected = EXAMPLE_1_FOOTER_WIDTH.dp, actual = footer.width)
        assertDpEquals(expected = EXAMPLE_1_FOOTER_HEIGHT.dp, actual = footer.height)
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
