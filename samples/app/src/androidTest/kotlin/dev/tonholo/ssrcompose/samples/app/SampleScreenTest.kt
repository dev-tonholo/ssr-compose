package dev.tonholo.ssrcompose.samples.app

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.tonholo.ssrcompose.consumer.LocalStateLedMeasurements
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import org.junit.Rule
import org.junit.Test

@OptIn(InternalSsrComposeApi::class)
class SampleScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_sample_screen__when_switch_is_turned_on__then_content_uses_state_led_measurements() {
        // Arrange
        compose.setContent {
            SampleScreen {
                BasicText(text = if (LocalStateLedMeasurements.current) "Enabled in content" else "Disabled in content")
            }
        }
        compose.onNodeWithText("Disabled in content").assertExists()

        // Act
        compose.onNodeWithText("State-led measurements").performClick()

        // Assert
        compose.onNodeWithText("Enabled in content").assertExists()
    }
}
