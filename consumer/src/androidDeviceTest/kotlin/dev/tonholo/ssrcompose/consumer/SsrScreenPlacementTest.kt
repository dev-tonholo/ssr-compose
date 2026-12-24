package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.PAY_NOW
import dev.tonholo.ssrcompose.consumer.testing.ScreenRobot
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.greeting
import dev.tonholo.ssrcompose.core.document.DocumentNode
import org.junit.Rule
import org.junit.Test

private const val CANCEL = "Cancel"
private const val FIRST_ID = 2
private const val SECOND_ID = 3
private const val PLACED_WIDTH = 120f
private const val PLACED_HEIGHT = 48f
private const val SECOND_X = 40f
private const val SECOND_Y = 80f

class SsrScreenPlacementTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val robot = ScreenRobot(composeRule = composeRule)

    @Test
    fun given_two_placed_components__when_shown__then_each_app_composable_draws_its_value_at_its_box() {
        // Arrange
        val first = greeting(title = PAY_NOW, id = FIRST_ID).placedAt(x = 0f, y = 0f)
        val second = greeting(title = CANCEL, id = SECOND_ID).placedAt(x = SECOND_X, y = SECOND_Y)
        val connection = FakeConnection(document = documentOf(first, second))

        // Act
        composeRule.setContent { robot.Screen(connection = { connection }) }
        robot.waitForText(text = CANCEL)
        val firstBounds = composeRule.onNodeWithText(text = PAY_NOW).getUnclippedBoundsInRoot()
        val secondBounds = composeRule.onNodeWithText(text = CANCEL).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = 0.dp, actual = firstBounds.left)
        assertDpEquals(expected = 0.dp, actual = firstBounds.top)
        assertDpEquals(expected = PLACED_WIDTH.dp, actual = firstBounds.width)
        assertDpEquals(expected = PLACED_HEIGHT.dp, actual = firstBounds.height)
        assertDpEquals(expected = SECOND_X.dp, actual = secondBounds.left)
        assertDpEquals(expected = SECOND_Y.dp, actual = secondBounds.top)
        assertDpEquals(expected = PLACED_WIDTH.dp, actual = secondBounds.width)
        assertDpEquals(expected = PLACED_HEIGHT.dp, actual = secondBounds.height)
    }
}

private fun DocumentNode.Component.placedAt(x: Float, y: Float): DocumentNode.Component = copy(
    x = x,
    y = y,
    width = PLACED_WIDTH,
    height = PLACED_HEIGHT,
    minWidth = PLACED_WIDTH,
    maxWidth = PLACED_WIDTH,
    minHeight = PLACED_HEIGHT,
    maxHeight = PLACED_HEIGHT,
)
