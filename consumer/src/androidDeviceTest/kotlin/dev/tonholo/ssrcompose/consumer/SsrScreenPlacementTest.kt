package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.PAY_NOW
import dev.tonholo.ssrcompose.consumer.testing.ScreenRobot
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.greeting
import kotlin.test.assertTrue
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
        val first = greeting(title = PAY_NOW, id = FIRST_ID)
            .copy(x = 0f, y = 0f, width = PLACED_WIDTH, height = PLACED_HEIGHT)
        val second = greeting(title = CANCEL, id = SECOND_ID)
            .copy(x = SECOND_X, y = SECOND_Y, width = PLACED_WIDTH, height = PLACED_HEIGHT)
        val connection = FakeConnection(document = documentOf(first, second))

        // Act
        composeRule.setContent { robot.Screen(connection = { connection }) }
        robot.waitForText(text = CANCEL)
        val firstBounds = composeRule.onNodeWithText(text = PAY_NOW).getUnclippedBoundsInRoot()
        val secondBounds = composeRule.onNodeWithText(text = CANCEL).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = 0.dp, actual = firstBounds.left)
        assertDpEquals(expected = 0.dp, actual = firstBounds.top)
        assertTrue(actual = firstBounds.right <= PLACED_WIDTH.dp)
        assertTrue(actual = firstBounds.bottom <= PLACED_HEIGHT.dp)
        assertDpEquals(expected = SECOND_X.dp, actual = secondBounds.left)
        assertDpEquals(expected = SECOND_Y.dp, actual = secondBounds.top)
        assertTrue(actual = secondBounds.right <= (SECOND_X + PLACED_WIDTH).dp)
        assertTrue(actual = secondBounds.bottom <= (SECOND_Y + PLACED_HEIGHT).dp)
    }
}
