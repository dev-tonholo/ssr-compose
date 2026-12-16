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
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val CARD_ID = 2
private const val OLD_TEXT_ID = 2
private const val NEW_TEXT_ID = 3
private const val CARD = "Card"
private const val CARD_TEXT = "Card content"
private const val OLD_TEXT = "Old screen"
private const val NEW_TEXT = "New screen"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DIFFERENT_HEIGHT_DP = 41f

class ConfirmedShowUiTest {
    @Test
    fun `given a matching pending first document, when measured, then its report leaves before it is shown`() {
        // Arrange
        val connection = FakeConnection()
        val reportGate = CompletableDeferred<Unit>()
        val measurementReachedConnection = CompletableDeferred<Unit>()
        connection.beforeSend = {
            if (connection.sent.size == 2) {
                measurementReachedConnection.complete(value = Unit)
                reportGate.await()
            }
        }
        deliverPendingFirstDocument(connection = connection)
        val bindings = cardBindings(heightDp = HEIGHT_DP)

        // Act
        var shownBeforeReportLeft = false
        var shownAfterReportLeft = false
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
            assertTrue(actual = scene.renderUntil { measurementReachedConnection.isCompleted })
            scene.render().close()
            shownBeforeReportLeft = scene.hasText(text = CARD_TEXT)
            reportGate.complete(value = Unit)
            shownAfterReportLeft = scene.awaitText(text = CARD_TEXT)
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
        }

        // Assert
        assertFalse(actual = shownBeforeReportLeft)
        assertTrue(actual = shownAfterReportLeft)
        assertEquals(
            expected = listOf(
                ConsumerMessage.OpenScreen::class,
                ConsumerMessage.ComponentMeasured::class,
                ConsumerMessage.ScreenApplied::class,
            ),
            actual = connection.messagesAfterIntroduction().map { message -> message::class },
        )
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = FIRST_REVISION, shown = true),
            actual = connection.messagesAfterIntroduction().last(),
        )
    }

    @Test
    fun `given a pending update with one pixel difference, when measured, then the old screen stays`() {
        // Arrange
        val connection = FakeConnection()
        deliverInitialShownDocument(connection = connection)
        val bindings = cardBindings(heightDp = DIFFERENT_HEIGHT_DP)
        val pendingUpdate = pendingUpdateDocument()

        // Act
        var oldStillShown = false
        var newShown = false
        runSsrScreen(connection = connection, bindings = bindings) { scene ->
            assertTrue(actual = scene.awaitText(text = OLD_TEXT))
            scene.awaitApplied(connection = connection, revision = FIRST_REVISION)
            connection.deliver(
                message = ProducerMessage.Screen(
                    screen = SCREEN,
                    revision = SECOND_REVISION,
                    pending = true,
                    content = pendingUpdate,
                ),
            )
            scene.awaitApplied(connection = connection, revision = SECOND_REVISION)
            scene.render().close()
            oldStillShown = scene.hasText(text = OLD_TEXT)
            newShown = scene.hasText(text = NEW_TEXT)
        }

        // Assert
        assertTrue(actual = oldStillShown)
        assertFalse(actual = newShown)
        assertEquals(
            expected = ConsumerMessage.ScreenApplied(revision = SECOND_REVISION, shown = false),
            actual = connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>().last(),
        )
        assertEquals(
            expected = listOf(Measurement(id = CARD_ID, width = WIDTH_DP, height = DIFFERENT_HEIGHT_DP)),
            actual = connection.messagesAfterIntroduction()
                .filterIsInstance<ConsumerMessage.ComponentMeasured>()
                .single()
                .components,
        )
    }

    private fun deliverPendingFirstDocument(connection: FakeConnection) {
        connection.deliver(message = ACCEPTED)
        val node = componentNode(id = CARD_ID, name = CARD).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = false,
        )
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = true,
                content = documentOf(node),
            ),
        )
    }

    private fun deliverInitialShownDocument(connection: FakeConnection) {
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = false,
                content = documentOf(
                    DocumentNode.Text(
                        id = OLD_TEXT_ID,
                        x = 0f,
                        y = 0f,
                        width = WIDTH_DP,
                        height = HEIGHT_DP,
                        text = OLD_TEXT,
                        style = plainStyle(),
                    ),
                ),
            ),
        )
    }

    private fun pendingUpdateDocument() = documentOf(
        DocumentNode.Text(
            id = NEW_TEXT_ID,
            x = 0f,
            y = 0f,
            width = WIDTH_DP,
            height = HEIGHT_DP,
            text = NEW_TEXT,
            style = plainStyle(),
        ),
        componentNode(id = CARD_ID, name = CARD).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = false,
        ),
    )

    private fun cardBindings(heightDp: Float) = ComponentBindings {
        bind(CARD) {
            Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = heightDp.dp)) {
                BasicText(text = CARD_TEXT)
            }
        }
    }

    private suspend fun ImageComposeScene.awaitApplied(connection: FakeConnection, revision: Long) {
        renderUntil {
            connection.messagesAfterIntroduction()
                .filterIsInstance<ConsumerMessage.ScreenApplied>()
                .any { applied -> applied.revision == revision }
        }
    }
}
