package dev.tonholo.ssrcompose.consumer.internal.document

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val SCROLL_ID = 2
private const val FIRST_ROW_ID = 10
private const val ROW_COUNT = 1_000
private const val ROW_HEIGHT = 20f
private const val VIEWPORT = 100f
private const val ROWS_ON_SCREEN = 5
private const val MIDDLE_ROW = 500
private const val MOST_SCROLL_STEPS = 600
private const val ROW_PREFIX = "Row "

class ScrollAccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_thousand_rows__when_at_the_top__then_a_service_gets_only_the_rows_on_screen() {
        // Arrange
        composeRule.setContent { DrawnTestDocument(document = thousandRows()) }

        // Act
        val seen = composeRule.rowsAServiceGets()

        // Assert
        assertEquals(expected = rowTexts(first = 0), actual = seen)
    }

    @Test
    fun given_a_thousand_rows__when_scrolled_to_row_500__then_a_service_gets_only_the_rows_on_screen() {
        // Arrange
        composeRule.setContent { DrawnTestDocument(document = thousandRows()) }
        composeRule.scrollByDp(delta = MIDDLE_ROW * ROW_HEIGHT)

        // Act
        val seen = composeRule.rowsAServiceGets()

        // Assert
        assertEquals(expected = rowTexts(first = MIDDLE_ROW), actual = seen)
    }

    @Test
    fun given_a_thousand_rows__when_scrolled_to_the_end__then_a_service_gets_only_the_rows_on_screen() {
        // Arrange
        composeRule.setContent { DrawnTestDocument(document = thousandRows()) }
        composeRule.scrollByDp(delta = ROW_COUNT * ROW_HEIGHT)

        // Act
        val seen = composeRule.rowsAServiceGets()

        // Assert
        assertEquals(expected = rowTexts(first = ROW_COUNT - ROWS_ON_SCREEN), actual = seen)
    }

    @Test
    fun given_a_thousand_rows__when_a_service_scrolls_forward_repeatedly__then_it_reaches_and_reads_the_last_row() {
        // Arrange
        composeRule.setContent { DrawnTestDocument(document = thousandRows()) }
        val lastRow = "$ROW_PREFIX${ROW_COUNT - 1}"
        var steps = 0

        // Act
        while (lastRow !in composeRule.rowsAServiceGets() && steps < MOST_SCROLL_STEPS) {
            assertTrue(actual = composeRule.scrollForwardAsAService())
            steps++
        }

        // Assert
        assertTrue(actual = lastRow in composeRule.rowsAServiceGets())
    }

    @Test
    fun given_a_thousand_rows__when_a_service_asks_the_container__then_it_offers_scroll_forward() {
        // Arrange
        composeRule.setContent { DrawnTestDocument(document = thousandRows()) }

        // Act
        val offered = composeRule.containerActionsOfferedToAService()

        // Assert
        assertTrue(actual = AccessibilityNodeInfo.ACTION_SCROLL_FORWARD in offered)
    }
}

private fun thousandRows() = documentOf(
    DocumentNode.Scroll(
        id = SCROLL_ID,
        x = 0f,
        y = 0f,
        width = VIEWPORT,
        height = VIEWPORT,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = VIEWPORT,
        contentHeight = ROW_COUNT * ROW_HEIGHT,
        children = (0 until ROW_COUNT).map { index ->
            DocumentNode.Text(
                id = FIRST_ROW_ID + index,
                x = 0f,
                y = index * ROW_HEIGHT,
                width = VIEWPORT,
                height = ROW_HEIGHT,
                text = "$ROW_PREFIX$index",
                style = plainStyle(),
            )
        },
    ),
)

private fun rowTexts(first: Int) = (first until first + ROWS_ON_SCREEN).map { index -> "$ROW_PREFIX$index" }

private fun ComposeContentTestRule.scrollByDp(delta: Float) {
    val deltaPx = with(density) { delta.dp.toPx() }
    onNode(matcher = hasScrollAction()).performSemanticsAction(key = SemanticsActions.ScrollBy) { scrollBy ->
        scrollBy(0f, deltaPx)
    }
    waitForIdle()
}

/** The texts of the rows that the view's accessibility node provider answers with, as a service would ask for them. */
private fun ComposeContentTestRule.rowsAServiceGets(): List<String> {
    val ids = onAllNodes(matcher = hasText(text = ROW_PREFIX, substring = true), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { node -> node.id }
    val provider = providerOfTheView()
    return runOnUiThread {
        ids.mapNotNull { id -> provider.createAccessibilityNodeInfo(id) }
            .filter { info -> info.isVisibleToUser && info.text != null }
            .map { info -> info.text.toString() }
    }.sortedBy { text -> text.removePrefix(prefix = ROW_PREFIX).toInt() }
}

private fun ComposeContentTestRule.containerActionsOfferedToAService(): List<Int> {
    val id = onNode(matcher = hasScrollAction()).fetchSemanticsNode().id
    val provider = providerOfTheView()
    return runOnUiThread {
        provider.createAccessibilityNodeInfo(id)?.actionList.orEmpty().map { action -> action.id }
    }
}

private fun ComposeContentTestRule.scrollForwardAsAService(): Boolean {
    val id = onNode(matcher = hasScrollAction()).fetchSemanticsNode().id
    val provider = providerOfTheView()
    val done = runOnUiThread {
        provider.performAction(id, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null)
    }
    waitForIdle()
    return done
}

private fun ComposeContentTestRule.providerOfTheView() =
    requireNotNull(value = (onRoot().fetchSemanticsNode().root as View).accessibilityNodeProvider)
