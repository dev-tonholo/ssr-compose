package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull

private const val NUMBER = 3
private val unansweredTimeout = 50.milliseconds

class LoadClientAnswerTest {
    private val listener = FakeClientListener()

    @Test
    fun `given answer shown, when the first screen and an update arrive, then both are answered shown`() = runTest {
        // Arrange
        val first = screenOfItsOwn()
        val update = first.copy(revision = first.revision + 1)
        val client = LoadClient(
            number = NUMBER,
            screen = LoadScreen.Rows,
            listener = listener,
            answer = UpdateAnswer.Shown,
        )

        // Act
        client.send(frame = CODEC.encode(message = first))
        val firstAnswer = assertIs<ConsumerMessage.ScreenApplied>(
            value = CODEC.decodeConsumerMessage(frame = client.incoming.first()),
        )
        client.send(frame = CODEC.encode(message = update))
        val updateAnswer = assertIs<ConsumerMessage.ScreenApplied>(
            value = CODEC.decodeConsumerMessage(frame = client.incoming.first()),
        )

        // Assert
        assertEquals(expected = first.revision, actual = firstAnswer.revision)
        assertEquals(expected = true, actual = firstAnswer.shown)
        assertEquals(expected = update.revision, actual = updateAnswer.revision)
        assertEquals(expected = true, actual = updateAnswer.shown)
    }

    @Test
    fun `given answer declined, when the first screen and an update arrive, then update is declined`() = runTest {
        // Arrange
        val first = screenOfItsOwn()
        val update = first.copy(revision = first.revision + 1)
        val client = LoadClient(
            number = NUMBER,
            screen = LoadScreen.Rows,
            listener = listener,
            answer = UpdateAnswer.Declined,
        )

        // Act
        client.send(frame = CODEC.encode(message = first))
        val firstAnswer = assertIs<ConsumerMessage.ScreenApplied>(
            value = CODEC.decodeConsumerMessage(frame = client.incoming.first()),
        )
        client.send(frame = CODEC.encode(message = update))
        val updateAnswer = assertIs<ConsumerMessage.ScreenApplied>(
            value = CODEC.decodeConsumerMessage(frame = client.incoming.first()),
        )

        // Assert
        assertEquals(expected = true, actual = firstAnswer.shown)
        assertEquals(expected = update.revision, actual = updateAnswer.revision)
        assertEquals(expected = false, actual = updateAnswer.shown)
    }

    @Test
    fun `given answer waiting, when the first screen and an update arrive, then update is unanswered`() = runTest {
        // Arrange
        val first = screenOfItsOwn()
        val update = first.copy(revision = first.revision + 1)
        val client = LoadClient(
            number = NUMBER,
            screen = LoadScreen.Rows,
            listener = listener,
            answer = UpdateAnswer.Waiting,
        )

        // Act
        client.send(frame = CODEC.encode(message = first))
        val firstAnswer = assertIs<ConsumerMessage.ScreenApplied>(
            value = CODEC.decodeConsumerMessage(frame = client.incoming.first()),
        )
        client.send(frame = CODEC.encode(message = update))
        val updateFrame = withTimeoutOrNull(timeout = unansweredTimeout) { client.incoming.first() }

        // Assert
        assertEquals(expected = true, actual = firstAnswer.shown)
        assertNull(actual = updateFrame)
    }

    private suspend fun screenOfItsOwn(): ProducerMessage.Screen {
        val client = LoadClient(number = NUMBER, screen = LoadScreen.Rows, listener = listener)
        val recording = RecordingClient(client = client)
        val frame = served(producer = LoadProducer().producer, client = client, connection = recording) {
            recording.frames.receive()
            recording.frames.receive()
        }
        return assertIs<ProducerMessage.Screen>(value = CODEC.decodeProducerMessage(frame = frame))
    }
}
