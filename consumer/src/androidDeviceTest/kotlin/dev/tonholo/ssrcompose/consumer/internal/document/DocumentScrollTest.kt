package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.assertDpEquals
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import org.junit.Rule
import org.junit.Test

private const val SCROLL_ID = 2
private const val FAR_TEXT_ID = 3
private const val SCROLL_WIDTH = 200f
private const val SCROLL_HEIGHT = 100f
private const val CONTENT_HEIGHT = 300f
private const val FAR_TEXT = "Far down"
private const val FAR_TEXT_Y = 250f
private const val FAR_TEXT_HEIGHT = 20f
private const val SCROLLED_DP = 150f

class DocumentScrollTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_vertical_scroll_region__when_it_is_scrolled__then_its_content_moves_inside_it() {
        // Arrange
        val farText = DocumentNode.Text(
            id = FAR_TEXT_ID,
            x = 0f,
            y = FAR_TEXT_Y,
            width = SCROLL_WIDTH,
            height = FAR_TEXT_HEIGHT,
            text = FAR_TEXT,
            style = plainStyle(),
        )
        val scroll = DocumentNode.Scroll(
            id = SCROLL_ID,
            x = 0f,
            y = 0f,
            width = SCROLL_WIDTH,
            height = SCROLL_HEIGHT,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = SCROLL_WIDTH,
            contentHeight = CONTENT_HEIGHT,
            children = listOf(farText),
        )
        composeRule.setContent { DrawnTestDocument(document = documentOf(scroll)) }
        val scrolledPx = with(composeRule.density) { SCROLLED_DP.dp.toPx() }

        // Act
        composeRule.onNode(matcher = hasScrollAction()).performSemanticsAction(key = SemanticsActions.ScrollBy) {
            scrollBy -> scrollBy(0f, scrolledPx)
        }
        val bounds = composeRule.onNodeWithText(text = FAR_TEXT).getUnclippedBoundsInRoot()

        // Assert
        assertDpEquals(expected = (FAR_TEXT_Y - SCROLLED_DP).dp, actual = bounds.top)
    }
}
