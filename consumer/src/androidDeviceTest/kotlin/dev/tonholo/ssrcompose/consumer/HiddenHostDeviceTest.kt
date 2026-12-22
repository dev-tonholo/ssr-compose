package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.reportsFor
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.wholePixels
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ScreenApplied
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val SHOWN_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val CARD_ID = 2
private const val OTHER_CARD_ID = 3
private const val OLD_TEXT_ID = 4
private const val NEW_TEXT_ID = 5
private const val CARD = "Card"
private const val OLD_TEXT = "Old screen"
private const val NEW_TEXT = "New screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val GROWN_HEIGHT_DP = 60f

class HiddenHostDeviceTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val connection = FakeConnection(document = documentOf(textNode(id = OLD_TEXT_ID, text = OLD_TEXT)))
    private var isMeasured by mutableStateOf(value = true)

    @Test
    fun given_a_hidden_parent__when_a_component_grows__then_its_size_leaves_and_the_old_screen_waits_for_the_update() {
        // Arrange
        composeRule.showSsrScreen(connection = connection, bindings = growingCard(), host = { Host(content = it) })
        awaitApplied(revision = SHOWN_REVISION, shown = true)
        hideParent()

        // Act
        connection.show(document = pendingDocument(cardId = CARD_ID), pending = true)
        awaitApplied(revision = SECOND_REVISION, shown = false)
        awaitReport(revision = SECOND_REVISION)
        val reported = connection.reportsFor(revision = SECOND_REVISION).flatMap { report -> report.components }
        showParent()
        val oldScreenOnReturn = composeRule.onNodeWithText(text = OLD_TEXT).isDisplayed()
        connection.show(document = grownDocument())
        awaitApplied(revision = THIRD_REVISION, shown = true)

        // Assert
        assertEquals(expected = listOf(grownCard(id = CARD_ID)), actual = reported)
        assertTrue(actual = oldScreenOnReturn)
        assertTrue(actual = composeRule.onNodeWithText(text = NEW_TEXT).isDisplayed())
    }

    @Test
    fun given_a_rejected_document__when_the_parent_hides_and_another_arrives__then_its_size_leaves_while_hidden() {
        // Arrange
        composeRule.showSsrScreen(connection = connection, bindings = tallCard(), host = { Host(content = it) })
        awaitApplied(revision = SHOWN_REVISION, shown = true)
        connection.show(document = pendingDocument(cardId = CARD_ID), pending = true)
        awaitApplied(revision = SECOND_REVISION, shown = false)
        hideParent()

        // Act
        connection.show(document = pendingDocument(cardId = OTHER_CARD_ID), pending = true)
        awaitApplied(revision = THIRD_REVISION, shown = false)
        awaitReport(revision = THIRD_REVISION)

        // Assert
        assertEquals(
            expected = listOf(grownCard(id = OTHER_CARD_ID)),
            actual = connection.reportsFor(revision = THIRD_REVISION).flatMap { report -> report.components },
        )
    }

    /** Stays composed, and measures and places its content only while [isMeasured]. */
    @Composable
    private fun Host(content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            if (!isMeasured) return@Layout layout(width = 0, height = 0) {}
            val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
            layout(width = constraints.maxWidth, height = constraints.maxHeight) {
                placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }
    }

    private fun grownCard(id: Int) = with(composeRule.density) {
        Measurement(id = id, width = wholePixels(dp = WIDTH_DP), height = wholePixels(dp = GROWN_HEIGHT_DP))
    }

    private fun hideParent() {
        isMeasured = false
        composeRule.waitForIdle()
    }

    private fun showParent() {
        isMeasured = true
        composeRule.waitForIdle()
    }

    private fun awaitApplied(revision: Long, shown: Boolean) {
        val applied = ScreenApplied(revision = revision, shown = shown)
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { applied in connection.sentMessages }
    }

    private fun awaitReport(revision: Long) =
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) {
            connection.reportsFor(revision = revision).isNotEmpty()
        }
}

private fun pendingDocument(cardId: Int) = documentOf(
    textNode(id = NEW_TEXT_ID, text = NEW_TEXT),
    cardNode(id = cardId, height = HEIGHT_DP).copy(measured = false),
)

private fun grownDocument() = documentOf(
    textNode(id = NEW_TEXT_ID, text = NEW_TEXT),
    cardNode(id = CARD_ID, height = GROWN_HEIGHT_DP),
)

private fun cardNode(id: Int, height: Float) =
    componentNode(id = id, name = CARD).copy(y = HEIGHT_DP, width = WIDTH_DP, height = height)

private fun textNode(id: Int, text: String) = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = WIDTH_DP,
    height = HEIGHT_DP,
    text = text,
    style = plainStyle(),
)

private fun growingCard() = ComponentBindings {
    bind(name = CARD) {
        var height by remember { mutableStateOf(value = HEIGHT_DP) }
        LaunchedEffect(Unit) { height = GROWN_HEIGHT_DP }
        Box { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = height.dp)) }
    }
}

private fun tallCard() = ComponentBindings {
    bind(name = CARD) { Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = GROWN_HEIGHT_DP.dp)) }
}
