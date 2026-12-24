@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ScreenApplied
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val FIRST_MESSAGE = ScreenApplied(revision = 1, shown = true)
private val SECOND_MESSAGE = ScreenApplied(revision = 2, shown = true)

class MessageSenderTest {
    @Test
    fun `given a message that is slow to leave, when a second is given, then it leaves after the first`() = runTest {
        // Arrange
        val connection = FakeConnection()
        val released = CompletableDeferred<Unit>()
        connection.beforeSend = {
            connection.beforeSend = {}
            released.await()
        }
        val sender = runningSender(connection = connection)
        backgroundScope.launch { sender.send(message = FIRST_MESSAGE) }
        runCurrent()

        // Act
        backgroundScope.launch { sender.send(message = SECOND_MESSAGE) }
        runCurrent()
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val sent = connection.sent.map { frame -> CODEC.decodeConsumerMessage(frame = frame) }
        assertEquals(expected = listOf(FIRST_MESSAGE, SECOND_MESSAGE), actual = sent)
    }

    @Test
    fun `given a message on its way, when it has not left, then the one who gave it still waits`() = runTest {
        // Arrange
        val connection = FakeConnection()
        val released = CompletableDeferred<Unit>()
        connection.beforeSend = { released.await() }
        val sender = runningSender(connection = connection)

        // Act
        val giving = backgroundScope.launch { sender.send(message = FIRST_MESSAGE) }
        runCurrent()
        val doneBeforeItLeft = giving.isCompleted
        released.complete(value = Unit)
        runCurrent()

        // Assert
        assertFalse(actual = doneBeforeItLeft)
        assertTrue(actual = giving.isCompleted)
    }
}

private fun TestScope.runningSender(connection: FakeConnection) =
    MessageSender(connection = connection, codec = CODEC).also { sender ->
        backgroundScope.launch { sender.run() }
    }
