package dev.tonholo.ssrcompose.consumer

import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.exampleOne
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertTrue

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val DOCUMENT_TEXT = "Served by the producer"
private const val UPDATED_TEXT = "Updated by the producer"
private const val UPDATED_TEXT_ID = 2
private const val UPDATED_TEXT_WIDTH_DP = 200f
private const val UPDATED_TEXT_HEIGHT_DP = 24f
private val UPDATED_DOCUMENT = documentOf(
    DocumentNode.Text(
        id = UPDATED_TEXT_ID,
        x = 0f,
        y = 0f,
        width = UPDATED_TEXT_WIDTH_DP,
        height = UPDATED_TEXT_HEIGHT_DP,
        text = UPDATED_TEXT,
        style = plainStyle(),
    ),
)

class DesktopSsrScreenTest {
    @Test
    fun `given a desktop screen, when a document arrives, then its text is shown`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = FIRST_REVISION,
                pending = false,
                content = exampleOne,
            ),
        )

        // Act
        var shown = false
        runSsrScreen(connection = connection) { scene -> shown = scene.awaitText(text = DOCUMENT_TEXT) }

        // Assert
        assertTrue(actual = shown, message = "The desktop scene never showed the document text")
    }

    @Test
    fun `given a desktop screen showing a document, when a second one arrives, then the second is shown`() {
        // Arrange
        val connection = FakeConnection()
        connection.deliver(message = ACCEPTED)
        listOf(FIRST_REVISION to exampleOne, SECOND_REVISION to UPDATED_DOCUMENT).forEach { [revision, document] ->
            connection.deliver(
                message = ProducerMessage.Screen(
                    screen = SCREEN,
                    revision = revision,
                    pending = false,
                    content = document,
                ),
            )
        }

        // Act
        var shown = false
        runSsrScreen(connection = connection) { scene -> shown = scene.awaitText(text = UPDATED_TEXT) }

        // Assert
        assertTrue(actual = shown, message = "The desktop scene never showed the second document")
    }
}
