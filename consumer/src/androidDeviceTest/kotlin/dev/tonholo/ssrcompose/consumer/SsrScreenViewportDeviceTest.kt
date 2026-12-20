package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.APP
import dev.tonholo.ssrcompose.consumer.testing.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.PAY_NOW
import dev.tonholo.ssrcompose.consumer.testing.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.ScreenRobot
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.greeting
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private val PADDED_WIDTH = 200.dp
private val PADDED_HEIGHT = 300.dp
private val PADDING = 16.dp
private const val FRACTIONAL_DENSITY = 175f / 160f
private const val PADDING_SIDE_COUNT = 2
private const val FLOAT_TOLERANCE_DP = 0.01f

class SsrScreenViewportDeviceTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val robot = ScreenRobot(composeRule = composeRule)

    @Test
    fun given_padding_in_the_screen_modifier__when_the_screen_opens__then_the_viewport_is_inside_the_padding() {
        // Arrange
        val connection = FakeConnection(document = documentOf(greeting()))
        val density = Density(density = FRACTIONAL_DENSITY)

        // Act
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides density) {
                SsrScreen(
                    screen = SCREEN,
                    bindings = robot.bindings,
                    catalogVersion = CATALOG_VERSION,
                    connection = { connection },
                    app = APP,
                    modifier = Modifier.requiredSize(width = PADDED_WIDTH, height = PADDED_HEIGHT)
                        .padding(all = PADDING),
                )
            }
        }
        robot.waitForText(text = PAY_NOW)

        // Assert
        val viewport = connection.sentMessages.filterIsInstance<ConsumerMessage.OpenScreen>().single().viewport
        val expectedWidth = with(density) {
            (PADDED_WIDTH.roundToPx() - PADDING.roundToPx() * PADDING_SIDE_COUNT).toDp().value
        }
        val expectedHeight = with(density) {
            (PADDED_HEIGHT.roundToPx() - PADDING.roundToPx() * PADDING_SIDE_COUNT).toDp().value
        }
        assertEquals(expected = expectedWidth, actual = viewport.width, absoluteTolerance = FLOAT_TOLERANCE_DP)
        assertEquals(expected = expectedHeight, actual = viewport.height, absoluteTolerance = FLOAT_TOLERANCE_DP)
    }
}
