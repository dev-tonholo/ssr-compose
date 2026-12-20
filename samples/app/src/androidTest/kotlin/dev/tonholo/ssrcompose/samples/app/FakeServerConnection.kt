package dev.tonholo.ssrcompose.samples.app

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** A server for a test: it accepts the introduction, then passes every other consumer message to [onMessage]. */
@OptIn(InternalSsrComposeApi::class)
internal abstract class FakeServerConnection : Connection {
    protected val codec = MessageCodec.json()
    private val inbox = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private var introduced = false

    override val incoming = inbox.receiveAsFlow()

    override suspend fun send(frame: ByteArray) {
        if (!introduced) {
            codec.decodeFirstFrame(frame = frame)
            introduced = true
            deliver(
                message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion)),
            )
            return
        }
        onMessage(message = codec.decodeConsumerMessage(frame = frame))
    }

    protected abstract suspend fun onMessage(message: ConsumerMessage)

    protected suspend fun deliver(message: ProducerMessage) {
        deliver(frame = codec.encode(message = message))
    }

    protected suspend fun deliver(frame: ByteArray) {
        inbox.send(element = frame)
    }

    override fun close() {
        inbox.close()
    }
}
