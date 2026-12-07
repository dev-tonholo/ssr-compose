package dev.tonholo.ssrcompose.samples.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test

private const val TITLE = "Release notes"
private const val COUNT = 73L
private const val SCREEN_TIMEOUT_MILLIS = 10_000L

class HomeBindingsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_home_document__when_rendered__then_title_count_and_slot_are_shown() {
        // Arrange
        val connection = FakeHomeConnection(title = TITLE, count = COUNT)
        var mismatch: ScreenProblem? = null

        // Act
        compose.setContent {
            SsrScreen(
                screen = "home",
                bindings = HomeBindings,
                catalogVersion = CatalogVersion(value = "1"),
                connection = { connection },
                app = AppIdentity(version = "1.0", variant = "debug", flavor = "current"),
                modifier = Modifier.fillMaxSize(),
                unavailable = { problem, _ ->
                    BasicText(text = problem.toString())
                    SideEffect { mismatch = problem }
                },
            )
        }
        val ticker = compose.onNodeWithText(COUNT.toString())
        compose.waitUntil(timeoutMillis = SCREEN_TIMEOUT_MILLIS) {
            mismatch != null || compose.onAllNodesWithText(COUNT.toString()).fetchSemanticsNodes().isNotEmpty()
        }

        // Assert
        assertNull(actual = mismatch)
        compose.onNodeWithText(TITLE).assertExists()
        ticker.assertExists()
        compose.onNodeWithText(HOME_SLOT_TEXT).assertExists()
    }
}
