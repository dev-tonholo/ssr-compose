package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import org.junit.Rule
import org.junit.Test

private const val SWITCHER_ID = 2
private const val FIRST_VARIANT_TEXT_ID = 3
private const val SECOND_VARIANT_TEXT_ID = 4
private const val SWITCHER_X = 30f
private const val SWITCHER_Y = 40f
private const val SWITCHER_WIDTH = 200f
private const val SWITCHER_HEIGHT = 30f
private const val VARIANT_TEXT_X = 5f
private const val VARIANT_TEXT_Y = 5f
private const val VARIANT_TEXT_HEIGHT = 20f
private const val SECOND_VARIANT = 1
private const val FIRST_VARIANT_TEXT = "First variant"
private const val SECOND_VARIANT_TEXT = "Second variant"

private fun variantText(id: Int, text: String) = DocumentNode.Text(
    id = id,
    x = VARIANT_TEXT_X,
    y = VARIANT_TEXT_Y,
    width = SWITCHER_WIDTH - VARIANT_TEXT_X,
    height = VARIANT_TEXT_HEIGHT,
    text = text,
    style = plainStyle(),
)

class DocumentSwitcherTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_switcher_with_its_second_variant_selected__when_drawn__then_only_that_variant_draws_at_its_box() {
        // Arrange
        val switcher = DocumentNode.Switcher(
            id = SWITCHER_ID,
            x = SWITCHER_X,
            y = SWITCHER_Y,
            width = SWITCHER_WIDTH,
            height = SWITCHER_HEIGHT,
            selected = SECOND_VARIANT,
            largestWidth = SWITCHER_WIDTH,
            largestHeight = SWITCHER_HEIGHT,
            variants = listOf(
                listOf(variantText(id = FIRST_VARIANT_TEXT_ID, text = FIRST_VARIANT_TEXT)),
                listOf(variantText(id = SECOND_VARIANT_TEXT_ID, text = SECOND_VARIANT_TEXT)),
            ),
        )

        // Act
        composeRule.setContent { DrawnTestDocument(document = documentOf(switcher)) }
        val selected = composeRule.onNodeWithText(text = SECOND_VARIANT_TEXT).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = (SWITCHER_X + VARIANT_TEXT_X).dp, actual = selected.left)
        assertDpEquals(expected = (SWITCHER_Y + VARIANT_TEXT_Y).dp, actual = selected.top)
        composeRule.onNodeWithText(text = FIRST_VARIANT_TEXT).assertDoesNotExist()
    }
}
