package dev.tonholo.ssrcompose.consumer

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.awaitOpenedScreen
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.DeviceChanged
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test

class DeviceChangeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val connection = FakeConnection(document = documentOf())

    @Test
    fun given_an_accepted_app__when_the_theme_of_the_window_changes__then_one_device_change_is_sent() {
        // Arrange
        val introduced = showAcceptedScreen()

        // Act
        dispatchToWindow(configuration = configurationWithOtherTheme())
        awaitDeviceChange()

        // Assert
        assertEquals(expected = listOf(introduced.withOtherTheme()), actual = deviceChanges())
    }

    @Test
    fun given_an_accepted_app__when_the_same_configuration_comes_again__then_nothing_is_sent_before_the_next_change() {
        // Arrange
        val introduced = showAcceptedScreen()

        // Act
        repeat(times = 2) { dispatchToWindow(configuration = currentConfiguration()) }
        dispatchToWindow(configuration = configurationWithOtherTheme())
        awaitDeviceChange()

        // Assert
        assertEquals(expected = listOf(introduced.withOtherTheme()), actual = deviceChanges())
    }

    private fun showAcceptedScreen(): DeviceContext {
        composeRule.showSsrScreen(connection = connection, bindings = ComponentBindings {})
        composeRule.awaitOpenedScreen(connection = connection)
        composeRule.waitForIdle()
        return assertNotNull(actual = connection.introducedDevice)
    }

    private fun currentConfiguration(): Configuration =
        composeRule.runOnUiThread { Configuration(composeRule.activity.resources.configuration) }

    private fun configurationWithOtherTheme(): Configuration {
        val configuration = currentConfiguration()
        val night = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val otherNight = if (night == Configuration.UI_MODE_NIGHT_YES) {
            Configuration.UI_MODE_NIGHT_NO
        } else {
            Configuration.UI_MODE_NIGHT_YES
        }
        configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or otherNight
        return configuration
    }

    /** Hands [configuration] to the views of the activity, as Android does for a change the activity handles. */
    private fun dispatchToWindow(configuration: Configuration) {
        composeRule.runOnUiThread {
            composeRule.activity.window.decorView.dispatchConfigurationChanged(configuration)
        }
        composeRule.waitForIdle()
    }

    private fun awaitDeviceChange() {
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { deviceChanges().isNotEmpty() }
        composeRule.waitForIdle()
    }

    private fun deviceChanges(): List<DeviceContext> =
        connection.sentMessages.filterIsInstance<DeviceChanged>().map { message -> message.device }
}

private fun DeviceContext.withOtherTheme(): DeviceContext =
    copy(theme = if (theme == Theme.Dark) Theme.Light else Theme.Dark)
