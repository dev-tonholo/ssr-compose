package dev.tonholo.ssrcompose.consumer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.internal.session.UNAVAILABLE_REASON
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.exampleOne
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RETRY_LABEL = "Try again"
private const val UNREADABLE_MESSAGE = "The app could not read the answer from the server."
private const val REVISION = 1L
private const val DENSITY = 3f
private const val BOX_ID = 2
private const val BOX_WIDTH_DP = 100f
private const val TOO_TALL_DP = 100_000f

private val UNMEASURABLE_DOCUMENT = documentOf(
    DocumentNode.Box(
        id = BOX_ID,
        x = 0f,
        y = 0f,
        width = BOX_WIDTH_DP,
        height = TOO_TALL_DP,
        children = emptyList(),
    ),
)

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

    @Test
    fun `given an accepted session, when the server answers in JSON, then the answer is shown as unreadable`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        val answer = ProducerMessage.Screen(screen = SCREEN, revision = REVISION, pending = false, content = exampleOne)
        connection.deliverFrame(frame = MessageCodec.json().encode(message = answer))

        // Act
        var shown = false
        runSsrScreen(connection = connection) { scene ->
            shown = scene.awaitText(text = UNREADABLE_MESSAGE)
        }

        // Assert
        assertTrue(actual = shown, message = "The problem message was never shown")
        assertEquals(expected = 1, actual = connection.timesAskedForTheScreen())
    }

    @Test
    fun `given a box too tall for Compose at this density, when shown, then the answer is unreadable`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = REVISION,
                pending = false,
                content = UNMEASURABLE_DOCUMENT,
            ),
        )

        // Act
        var shown = false
        runSsrScreen(connection = connection, density = DENSITY) { scene ->
            shown = scene.awaitText(text = UNREADABLE_MESSAGE)
        }

        // Assert
        assertTrue(actual = shown, message = "The problem message was never shown")
    }
}
