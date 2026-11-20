package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test

private const val COMPONENT_ID = 2
private const val COMPONENT_X = 40f
private const val COMPONENT_Y = 60f
private const val COMPONENT_WIDTH = 120f
private const val COMPONENT_HEIGHT = 50f
private const val GREETING = "Greeting"
private const val OTHER = "Other"
private const val TITLE = "title"
private const val TITLE_TEXT = "Hi"
private const val OTHER_TEXT = "Another component"

private val greetingNode = DocumentNode.Component(
    id = COMPONENT_ID,
    x = COMPONENT_X,
    y = COMPONENT_Y,
    width = COMPONENT_WIDTH,
    height = COMPONENT_HEIGHT,
    maxWidth = COMPONENT_WIDTH,
    maxHeight = null,
    name = GREETING,
    values = mapOf(TITLE to DataValue.Text(value = TITLE_TEXT)),
)

class BoundComponentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_bound_component__when_drawn__then_its_binding_draws_its_values_inside_its_box() {
        // Arrange
        val bindings = ComponentBindings { bind(GREETING) { placed -> BasicText(text = placed.text(name = TITLE)) } }

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(greetingNode), bindings = bindings) }
        val bounds = composeRule.onNodeWithText(text = TITLE_TEXT).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = COMPONENT_X.dp, actual = bounds.left)
        assertDpEquals(expected = COMPONENT_Y.dp, actual = bounds.top)
    }

    @Test
    fun given_a_component_with_no_binding__when_drawn__then_nothing_draws_for_it() {
        // Arrange
        var otherCompositions = 0
        val bindings = ComponentBindings {
            bind(OTHER) {
                otherCompositions++
                BasicText(text = OTHER_TEXT)
            }
        }

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(greetingNode), bindings = bindings) }
        composeRule.waitForIdle()

        // Assert
        composeRule.onNodeWithText(text = OTHER_TEXT).assertDoesNotExist()
        composeRule.onRoot(useUnmergedTree = true).onChildren().assertCountEquals(expectedSize = 0)
        assertEquals(expected = 0, actual = otherCompositions)
    }
}
