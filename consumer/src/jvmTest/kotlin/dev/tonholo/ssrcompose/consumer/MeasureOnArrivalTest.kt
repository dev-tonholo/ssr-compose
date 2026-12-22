package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val TEXT_ID = 2
private const val CARD_ID = 3
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f

class MeasureOnArrivalTest {
    @Test
    fun `given a scene that resumes at once, when a matching document arrives, then it is reported and shown`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.show(revision = FIRST_REVISION, pending = false, content = documentOf(text(value = OLD_TEXT)))
        val bindings = ComponentBindings {
            bind(CARD) {
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = HEIGHT_DP.dp)) {
                    BasicText(text = CARD_TEXT)
                }
            }
        }

        // Act
        var shown = false
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            connection.show(revision = SECOND_REVISION, pending = true, content = documentOf(card()))
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            shown = scene.hasText(text = CARD_TEXT)
        }

        // Assert
        assertTrue(actual = shown)
        assertEquals(expected = 1, actual = connection.reportsFor(revision = SECOND_REVISION).size)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = true),
            actual = connection.applied().last(),
        )
    }
}

private fun FakeConnection.show(revision: Long, pending: Boolean, content: ScreenDocument) = deliver(
    message = ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = pending, content = content),
)

private fun FakeConnection.applied() =
    messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()

private fun FakeConnection.reportsFor(revision: Long) = messagesAfterIntroduction()
    .filterIsInstance<ConsumerMessage.ComponentMeasured>()
    .filter { report -> report.revision == revision }

private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long): Boolean =
    renderUntil { connection.applied().any { applied -> applied.revision == revision } }

private fun text(value: String, y: Float = 0f) = DocumentNode.Text(
    id = TEXT_ID,
    x = 0f,
    y = y,
    width = WIDTH_DP,
    height = HEIGHT_DP,
    text = value,
    style = plainStyle(),
)

private fun card(heightDp: Float = HEIGHT_DP) =
    componentNode(id = CARD_ID, name = CARD).copy(width = WIDTH_DP, height = heightDp, measured = false)
