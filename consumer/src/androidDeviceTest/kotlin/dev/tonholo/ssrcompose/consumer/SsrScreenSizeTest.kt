package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.testing.APP
import dev.tonholo.ssrcompose.consumer.testing.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.ScreenRobot
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private const val DENSITY = 3f
private const val TOO_TALL_DP = 100_000f
private const val ORDINARY_DP = 1_000f
private const val BOX_WIDTH_DP = 200f
private const val TEXT_HEIGHT_DP = 20f
private const val BOX_ID = 2
private const val TEXT_ID = 3
private const val INSIDE_TEXT = "Inside the box"
private const val UNREADABLE_MESSAGE = "The app could not read the answer from the server."
private const val SCROLL_ID = 2
private const val SCROLL_HEIGHT_DP = 200f
private const val LONG_CONTENT_DP = 100_000f
private const val END_TEXT_Y_DP = 99_900f
private const val END_TEXT = "Near the end"

private fun documentWithBoxOfHeight(height: Float) = documentOf(
    DocumentNode.Box(
        id = BOX_ID,
        x = 0f,
        y = 0f,
        width = BOX_WIDTH_DP,
        height = height,
        children = listOf(
            DocumentNode.Text(
                id = TEXT_ID,
                x = 0f,
                y = 0f,
                width = BOX_WIDTH_DP,
                height = TEXT_HEIGHT_DP,
                text = INSIDE_TEXT,
                style = plainStyle(),
            ),
        ),
    ),
)

private val LONG_SCROLL_DOCUMENT = documentOf(
    DocumentNode.Scroll(
        id = SCROLL_ID,
        x = 0f,
        y = 0f,
        width = BOX_WIDTH_DP,
        height = SCROLL_HEIGHT_DP,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = BOX_WIDTH_DP,
        contentHeight = LONG_CONTENT_DP,
        children = listOf(
            DocumentNode.Text(
                id = TEXT_ID,
                x = 0f,
                y = END_TEXT_Y_DP,
                width = BOX_WIDTH_DP,
                height = TEXT_HEIGHT_DP,
                text = END_TEXT,
                style = plainStyle(),
            ),
        ),
    ),
)

class SsrScreenSizeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val robot = ScreenRobot(composeRule = composeRule)

    private fun showAtDensity3(connection: FakeConnection) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                SsrScreen(
                    screen = SCREEN,
                    bindings = ComponentBindings {},
                    catalogVersion = CATALOG_VERSION,
                    connection = { connection },
                    app = APP,
                )
            }
        }
    }

    @Test
    fun given_a_box_100000_dp_tall_at_density_3__when_shown__then_the_answer_is_unreadable() {
        // Arrange
        val connection = FakeConnection(document = documentWithBoxOfHeight(height = TOO_TALL_DP))

        // Act
        showAtDensity3(connection = connection)
        robot.waitForText(text = UNREADABLE_MESSAGE)

        // Assert
        composeRule.onNodeWithText(text = INSIDE_TEXT).assertDoesNotExist()
    }

    @Test
    fun given_a_box_1000_dp_tall_at_density_3__when_shown__then_it_is_drawn() {
        // Arrange
        val connection = FakeConnection(document = documentWithBoxOfHeight(height = ORDINARY_DP))

        // Act
        showAtDensity3(connection = connection)
        robot.waitForText(text = INSIDE_TEXT)

        // Assert
        composeRule.onNodeWithText(text = INSIDE_TEXT).assertExists()
    }

    @Test
    fun given_scroll_content_100000_dp_tall_at_density_3__when_scrolled_to_the_end__then_the_last_text_is_placed() {
        // Arrange
        val connection = FakeConnection(document = LONG_SCROLL_DOCUMENT)
        showAtDensity3(connection = connection)
        robot.waitForText(text = END_TEXT)

        // Act
        composeRule.onNode(matcher = hasScrollAction()).performSemanticsAction(key = SemanticsActions.ScrollBy) {
            scrollBy -> scrollBy(0f, LONG_CONTENT_DP * DENSITY)
        }

        // Assert
        val text = composeRule.onNodeWithText(text = END_TEXT)
        text.assertIsDisplayed()
        val scrollTop = composeRule.onNode(matcher = hasScrollAction()).fetchSemanticsNode().positionInRoot.y
        val textTop = text.fetchSemanticsNode().positionInRoot.y
        val maxScrollDp = LONG_CONTENT_DP - SCROLL_HEIGHT_DP
        assertEquals(expected = (END_TEXT_Y_DP - maxScrollDp) * DENSITY, actual = textTop - scrollTop)
    }
}
