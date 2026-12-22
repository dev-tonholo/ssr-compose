package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertTrue

private const val RETRY_LABEL = "Try again"

private fun FakeConnection.timesAskedForTheScreen(): Int =
    messagesAfterIntroduction().count { message -> message is ConsumerMessage.OpenScreen }

private suspend fun ImageComposeScene.press(label: String) {
    check(awaitText(text = label)) { "$label was never shown" }
    val center = textNode(text = label).boundsInRoot.center
    sendPointerEvent(eventType = PointerEventType.Press, position = center)
    sendPointerEvent(eventType = PointerEventType.Release, position = center)
}

class DesktopSsrScreenProblemTest {
    @Test
    fun `given the default problem message, when retry is pressed, then the screen is asked for again`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
        )

        // Act
        var askedAgain = false
        runSsrScreen(connection = connection) { scene ->
            scene.press(label = RETRY_LABEL)
            askedAgain = scene.renderUntil { connection.timesAskedForTheScreen() == 2 }
        }

        // Assert
        assertTrue(actual = askedAgain, message = "The screen was not asked for again")
    }
}
