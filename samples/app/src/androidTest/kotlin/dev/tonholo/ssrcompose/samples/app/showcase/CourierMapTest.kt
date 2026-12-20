package dev.tonholo.ssrcompose.samples.app.showcase

import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val BACK = "Back"
private const val HALF_PROGRESS = 50
private const val ONE_PRESS = 1
private const val MAP_DESCRIPTION = "Courier map, the courier is $HALF_PROGRESS percent of the way to you"
private val MinimumTouchTarget = 48.dp

class CourierMapTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_a_back_dispatcher__when_back_is_tapped__then_the_dispatcher_receives_back() {
        // Arrange
        val host = FakeBackHost()
        compose.setContent {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides host) {
                CourierMap(progress = HALF_PROGRESS)
            }
        }

        // Act
        compose.onNodeWithContentDescription(BACK).performClick()

        // Assert
        assertEquals(expected = ONE_PRESS, actual = host.backPresses)
    }

    @Test
    fun given_no_back_dispatcher__when_the_map_is_shown__then_there_is_no_back_button() {
        // Arrange
        var dispatcherOwner: OnBackPressedDispatcherOwner? = FakeBackHost()
        compose.setContent {
            val appContext = LocalContext.current.applicationContext
            CompositionLocalProvider(LocalContext provides appContext, LocalView provides View(appContext)) {
                dispatcherOwner = LocalOnBackPressedDispatcherOwner.current
                CourierMap(progress = HALF_PROGRESS)
            }
        }

        // Act
        val back = compose.onAllNodesWithContentDescription(BACK)

        // Assert
        compose.onNodeWithContentDescription(MAP_DESCRIPTION).assertExists()
        assertNull(actual = dispatcherOwner)
        back.assertCountEquals(expectedSize = 0)
    }

    @Test
    fun given_the_courier_map__when_back_is_read__then_it_is_a_button_at_least_48_dp_wide_and_tall() {
        // Arrange
        compose.setContent { CourierMap(progress = HALF_PROGRESS) }

        // Act
        val back = compose.onNodeWithContentDescription(BACK)

        // Assert
        back.assert(SemanticsMatcher.expectValue(key = SemanticsProperties.Role, expectedValue = Role.Button))
        back.assert(hasClickAction())
        val bounds = back.getBoundsInRoot()
        assertTrue(actual = bounds.width >= MinimumTouchTarget && bounds.height >= MinimumTouchTarget)
    }
}

private class FakeBackHost : OnBackPressedDispatcherOwner {
    var backPresses = 0
        private set
    override val onBackPressedDispatcher = OnBackPressedDispatcher().apply {
        addCallback(onBackPressedCallback = object : OnBackPressedCallback(enabled = true) {
            override fun handleOnBackPressed() {
                backPresses++
            }
        })
    }
    override val lifecycle: Lifecycle = LifecycleRegistry.createUnsafe(owner = this)
}
