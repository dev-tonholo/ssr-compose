package dev.tonholo.ssrcompose.producer.animation

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val ALMOST_ALL = ANSWER_TIMEOUT - 1.milliseconds
private val ACCEPTED = ProducerMessage.Answered(
    answer = Answer.Accepted(contractVersion = screenIntroduction().contractVersion),
)

@OptIn(ExperimentalCoroutinesApi::class)
class LoadSessionTest {
    @Test
    fun `given a producer that never answers, when a screen is opened, then it fails at the deadline`() = runTest {
        // Arrange
        val session = sessionWith(producer = SilentProducer(answerAfter = null))

        // Act
        assertFailsWith<TimeoutCancellationException> { session.open(screen = NEW_SCREEN) }

        // Assert
        assertEquals(expected = ANSWER_TIMEOUT, actual = currentTime.milliseconds)
    }

    @Test
    fun `given a late answer and no document, when a screen is opened, then both share one deadline`() = runTest {
        // Arrange
        val session = sessionWith(producer = SilentProducer(answerAfter = ALMOST_ALL))

        // Act
        assertFailsWith<TimeoutCancellationException> { session.open(screen = NEW_SCREEN) }

        // Assert
        assertEquals(expected = ANSWER_TIMEOUT, actual = currentTime.milliseconds)
    }

    @Test
    fun `given a producer that sends once more as it stops, when a session closes, then its send still works`() =
        runTest {
            // Arrange
            val producer = LastWordProducer()
            val session = sessionWith(producer = producer)
            runCurrent()

            // Act
            session.close()

            // Assert
            assertTrue(actual = producer.sentLastWord, message = "The connection was closed before the producer stopped")
        }

    private fun TestScope.sessionWith(producer: Producer) =
        LoadSession(producer = producer, scope = backgroundScope, ackDelay = Duration.ZERO)
}

/** Keeps each connection open and sends no document. It accepts the session after [answerAfter], or never. */
private class SilentProducer(private val answerAfter: Duration?) : Producer {
    override val events: Flow<ProducerEvent> = emptyFlow()

    override suspend fun serve(connection: Connection) {
        if (answerAfter != null) {
            delay(duration = answerAfter)
            connection.send(frame = CODEC.encode(message = ACCEPTED))
        }
        awaitCancellation()
    }
}

/** Sends one more frame while it is being stopped, as a producer that is just encoding a document does. */
private class LastWordProducer : Producer {
    override val events: Flow<ProducerEvent> = emptyFlow()

    var sentLastWord = false
        private set

    override suspend fun serve(connection: Connection) {
        try {
            awaitCancellation()
        } finally {
            withContext(context = NonCancellable) { connection.send(frame = byteArrayOf()) }
            sentLastWord = true
        }
    }
}
