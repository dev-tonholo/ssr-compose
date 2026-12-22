package dev.tonholo.ssrcompose.consumer

import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CARD = "card"
private const val MISMATCH_MESSAGE = "This screen cannot be shown right now."
private const val CARD_ID = 2
private const val TEXT_ID = 3
private const val REVISION = 1L
private const val SETTLING_FRAMES = 10
private val DOCUMENT_WITH_UNKNOWN_FAMILY = documentOf(
    componentNode(id = CARD_ID, name = CARD).copy(measured = false),
    textNode(id = TEXT_ID, family = "unknown"),
)

class SsrScreenMissingFamilyTest {
    @Test
    fun `given an unknown family, when a screen arrives, then nothing of it is drawn or measured`() {
        // Arrange
        val pending = false

        // Act
        val outcome = showUnknownFamily(pending = pending)

        // Assert
        assertEquals(
            expected = Outcome(isMismatchShown = true, compositions = 0, measurements = 0),
            actual = outcome,
        )
    }

    @Test
    fun `given an unknown family, when a pending screen arrives, then nothing of it is measured`() {
        // Arrange
        val pending = true

        // Act
        val outcome = showUnknownFamily(pending = pending)

        // Assert
        assertEquals(
            expected = Outcome(isMismatchShown = true, compositions = 0, measurements = 0),
            actual = outcome,
        )
    }
}

/** Whether the mismatch was shown, how often the app's binding ran, and how many measurement reports were sent. */
private data class Outcome(val isMismatchShown: Boolean, val compositions: Int, val measurements: Int)

/** Shows a screen with an app component and a text in an unknown family, until it is answered and settled. */
private fun showUnknownFamily(pending: Boolean): Outcome {
    val connection = FakeConnection()
    connection.deliver(message = ACCEPTED)
    connection.deliver(
        message = ProducerMessage.Screen(
            screen = SCREEN,
            revision = REVISION,
            pending = pending,
            content = DOCUMENT_WITH_UNKNOWN_FAMILY,
        ),
    )
    var isMismatchShown = false
    var compositions = 0
    val bindings = ComponentBindings { bind(name = CARD) { compositions++ } }
    runSsrScreen(connection = connection, bindings = bindings) { scene ->
        isMismatchShown = scene.awaitText(text = MISMATCH_MESSAGE)
        var frames = 0
        scene.renderUntil { ++frames == SETTLING_FRAMES }
    }
    val measurements = connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ComponentMeasured>()
    return Outcome(
        isMismatchShown = isMismatchShown,
        compositions = compositions,
        measurements = measurements.size,
    )
}
