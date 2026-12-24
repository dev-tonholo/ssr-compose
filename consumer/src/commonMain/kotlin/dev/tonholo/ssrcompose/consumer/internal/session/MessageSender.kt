package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel

/**
 * Sends the messages of one conversation over [connection], one at a time and in the order [send] was called.
 * They are encoded and sent where [run] was called.
 */
internal class MessageSender(private val connection: Connection, private val codec: MessageCodec) {
    private val queued = Channel<QueuedMessage>()

    /** Returns once [message] has left. */
    suspend fun send(message: ConsumerMessage) {
        val queuedMessage = QueuedMessage(message = message)
        queued.send(element = queuedMessage)
        queuedMessage.left.await()
    }

    /** Sends what [send] is given, until cancelled. */
    suspend fun run(): Nothing {
        while (true) {
            val next = queued.receive()
            connection.send(frame = codec.encode(message = next.message))
            next.left.complete(value = Unit)
        }
    }

    private class QueuedMessage(val message: ConsumerMessage) {
        val left = CompletableDeferred<Unit>()
    }
}
