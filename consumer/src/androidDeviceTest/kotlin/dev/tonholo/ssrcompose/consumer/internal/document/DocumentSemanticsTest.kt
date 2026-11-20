package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import org.junit.Rule
import org.junit.Test

private const val FIRST_ID = 2
private const val SECOND_ID = 3
private const val NODE_WIDTH = 120f
private const val NODE_HEIGHT = 40f
private const val SECOND_Y = 60f
private const val PLACED_X = 30f
private const val PLACED_Y = 50f
private const val BUTTON_DESCRIPTION = "Add one"
private const val TAB_DESCRIPTION = "Second page"
private const val HEADING_TEXT = "Today"
private const val DESCRIBED_TEXT = "3/5"
private const val TEXT_DESCRIPTION = "3 of 5 done"

class DocumentSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_boxes_with_a_description_and_a_role__when_drawn__then_each_is_found_with_its_role() {
        // Arrange
        val button = DocumentNode.Box(
            id = FIRST_ID,
            x = 0f,
            y = 0f,
            width = NODE_WIDTH,
            height = NODE_HEIGHT,
            semantics = NodeSemantics(description = BUTTON_DESCRIPTION, role = NodeRole.Button),
        )
        val tab = DocumentNode.Box(
            id = SECOND_ID,
            x = 0f,
            y = SECOND_Y,
            width = NODE_WIDTH,
            height = NODE_HEIGHT,
            semantics = NodeSemantics(description = TAB_DESCRIPTION, role = NodeRole.Tab),
        )

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(button, tab)) }

        // Assert
        composeRule.onNodeWithContentDescription(label = BUTTON_DESCRIPTION)
            .assert(matcher = hasRole(role = Role.Button))
        composeRule.onNodeWithContentDescription(label = TAB_DESCRIPTION).assert(matcher = hasRole(role = Role.Tab))
    }

    @Test
    fun given_a_heading_text__when_drawn__then_the_node_with_its_text_is_a_heading() {
        // Arrange
        val heading = textWith(text = HEADING_TEXT, semantics = NodeSemantics(heading = true))

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(heading)) }

        // Assert
        composeRule.onNodeWithText(text = HEADING_TEXT)
            .assert(matcher = SemanticsMatcher.keyIsDefined(key = SemanticsProperties.Heading))
    }

    @Test
    fun given_a_text_with_a_description__when_drawn__then_it_is_found_by_its_text_and_description() {
        // Arrange
        val described = textWith(text = DESCRIBED_TEXT, semantics = NodeSemantics(description = TEXT_DESCRIPTION))

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(described)) }

        // Assert
        composeRule.onNodeWithText(text = DESCRIBED_TEXT).assertExists()
        composeRule.onNodeWithContentDescription(label = TEXT_DESCRIPTION).assertExists()
    }

    @Test
    fun given_a_text_with_semantics__when_drawn__then_it_stays_at_its_box() {
        // Arrange
        val heading = textWith(text = HEADING_TEXT, semantics = NodeSemantics(heading = true))
            .copy(x = PLACED_X, y = PLACED_Y)

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(heading)) }
        val bounds = composeRule.onNodeWithText(text = HEADING_TEXT).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = PLACED_X.dp, actual = bounds.left)
        assertDpEquals(expected = PLACED_Y.dp, actual = bounds.top)
        assertDpEquals(expected = NODE_WIDTH.dp, actual = bounds.width)
        assertDpEquals(expected = NODE_HEIGHT.dp, actual = bounds.height)
    }

    @Test
    fun given_a_box_with_no_semantics__when_drawn__then_nothing_has_a_description_or_a_role() {
        // Arrange
        val plain = DocumentNode.Box(id = FIRST_ID, x = 0f, y = 0f, width = NODE_WIDTH, height = NODE_HEIGHT)

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(plain)) }

        // Assert
        composeRule
            .onAllNodes(
                matcher = SemanticsMatcher.keyIsDefined(key = SemanticsProperties.ContentDescription) or
                    SemanticsMatcher.keyIsDefined(key = SemanticsProperties.Role),
                useUnmergedTree = true,
            )
            .assertCountEquals(expectedSize = 0)
    }
}

private fun hasRole(role: Role): SemanticsMatcher =
    SemanticsMatcher.expectValue(key = SemanticsProperties.Role, expectedValue = role)

private fun textWith(text: String, semantics: NodeSemantics) = DocumentNode.Text(
    id = FIRST_ID,
    x = 0f,
    y = 0f,
    width = NODE_WIDTH,
    height = NODE_HEIGHT,
    text = text,
    style = plainStyle(),
    semantics = semantics,
)
