package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.reportsFor
import dev.tonholo.ssrcompose.consumer.testing.showSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

private const val SHOWN_REVISION = 1L
private const val PENDING_REVISION = 2L
private const val CARD_ID = 2
private const val OLD_TEXT_ID = 3
private const val NEW_TEXT_ID = 4
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val NEW_TEXT = "New screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f

class ConfirmedShowDeviceTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun given_a_matching_pending_document__when_its_report_is_held__then_it_is_shown_before_the_report_leaves() {
        // Arrange
        val connection = FakeConnection(document = documentOf(textNode(id = OLD_TEXT_ID, text = OLD_TEXT)))
        val reportReachedSend = CompletableDeferred<Unit>()
        val reportRelease = CompletableDeferred<Unit>()
        composeRule.showSsrScreen(connection = connection, bindings = cardBindings())
        awaitScreenApplied(connection = connection, revision = SHOWN_REVISION)
        val sentBeforePending = connection.sentMessages.size
        connection.beforeSend = {
            reportReachedSend.complete(value = Unit)
            reportRelease.await()
        }

        // Act
        connection.show(document = pendingDocument(), pending = true)
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { reportReachedSend.isCompleted }
        val newTextDisplayedWhileHeld = composeRule.onNodeWithText(text = NEW_TEXT).isDisplayed()
        val oldTextNodesWhileHeld = composeRule.onAllNodesWithText(text = OLD_TEXT).fetchSemanticsNodes().size
        val reportsWhileHeld = connection.reportsFor(revision = PENDING_REVISION)
        reportRelease.complete(value = Unit)
        awaitScreenApplied(connection = connection, revision = PENDING_REVISION)
        val sentForPending = connection.sentMessages.drop(n = sentBeforePending)

        // Assert
        assertTrue(actual = newTextDisplayedWhileHeld, message = "The new text is not displayed while the report waits")
        assertEquals(expected = 0, actual = oldTextNodesWhileHeld)
        assertEquals(expected = emptyList(), actual = reportsWhileHeld)
        val card = Measurement(id = CARD_ID, width = wholePixels(dp = WIDTH_DP), height = wholePixels(dp = HEIGHT_DP))
        assertEquals(
            expected = listOf(
                ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(card)),
                ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true),
            ),
            actual = sentForPending,
        )
    }

    private fun wholePixels(dp: Float): Float = with(composeRule.density) { dp.dp.roundToPx().toDp().value }

    private fun awaitScreenApplied(connection: FakeConnection, revision: Long) {
        val shown = ConsumerMessage.ScreenApplied(revision = revision, shown = true)
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { shown in connection.sentMessages }
    }

    private fun pendingDocument() = documentOf(
        textNode(id = NEW_TEXT_ID, text = NEW_TEXT),
        componentNode(id = CARD_ID, name = CARD).copy(
            y = HEIGHT_DP,
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = false,
        ),
    )

    private fun textNode(id: Int, text: String) = DocumentNode.Text(
        id = id,
        x = 0f,
        y = 0f,
        width = WIDTH_DP,
        height = HEIGHT_DP,
        text = text,
        style = plainStyle(),
    )

    private fun cardBindings() = ComponentBindings {
        bind(name = CARD) {
            Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) {
                BasicText(text = CARD_TEXT)
            }
        }
    }
}
