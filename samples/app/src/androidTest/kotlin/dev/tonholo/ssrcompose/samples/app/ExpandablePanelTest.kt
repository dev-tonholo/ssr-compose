package dev.tonholo.ssrcompose.samples.app

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.tonholo.ssrcompose.samples.app.components.ExpandablePanel
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val PANEL = "panel"

class ExpandablePanelTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun given_collapsed_panel__when_tapped_and_recomposed_with_new_title__then_it_stays_taller() {
        // Arrange
        val title = mutableStateOf("Updates")
        compose.setContent {
            ExpandablePanel(title = title.value, modifier = Modifier.testTag(PANEL)) {
                BasicText(text = "Slot")
            }
        }
        val panel = compose.onNodeWithTag(PANEL)
        val collapsed = panel.heightInRoot()

        // Act
        compose.onNodeWithText("Show more").performClick()
        val expanded = panel.heightInRoot()
        compose.runOnIdle { title.value = "New title" }

        // Assert
        assertTrue(expanded > collapsed)
        compose.onNodeWithText("New title").assertExists()
        compose.onNodeWithText("Show less").assertExists()
        assertEquals(expected = expanded, actual = panel.heightInRoot())
    }

    @Test
    fun given_odd_width__when_collapsed__then_slot_is_beside_toggle() {
        // Arrange
        compose.setContent {
            val width = with(LocalDensity.current) { 301.toDp() }
            ExpandablePanel(title = "News", modifier = Modifier.width(width)) {
                BasicText(text = "Slot")
            }
        }

        // Act
        val toggle = compose.onNodeWithText("Show more").getUnclippedBoundsInRoot()
        val slot = compose.onNodeWithText("Slot").getUnclippedBoundsInRoot()

        // Assert
        assertTrue(slot.left >= toggle.right)
        assertTrue(slot.top < toggle.bottom)
    }
}

private fun SemanticsNodeInteraction.heightInRoot() = getUnclippedBoundsInRoot().let { it.bottom - it.top }
