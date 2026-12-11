package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

internal class FakeConnection(
    private val failOnSend: Boolean = false,
    private val failOnClose: Boolean = false,
    private val onClose: () -> Unit = {},
) : Connection {
    private val codec = MessageCodec.json()
    private val inbox = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    val sent = mutableListOf<ByteArray>()
    var closed = false
        private set
    var sendFailure: Throwable? = null
    var beforeSend: suspend () -> Unit = {}

    override val incoming: Flow<ByteArray> = inbox.receiveAsFlow()

    override suspend fun send(frame: ByteArray) {
        check(!failOnSend) { "The connection failed" }
        sendFailure?.let { throw it }
        beforeSend()
        sent += frame
    }

    override fun close() {
        onClose()
        closed = true
        inbox.close()
        check(!failOnClose) { "The connection failed to close" }
    }

    fun deliver(message: ProducerMessage) {
        inbox.trySend(element = codec.encode(message = message))
    }

    fun deliverFrame(frame: ByteArray) {
        inbox.trySend(element = frame)
    }

    fun end() {
        inbox.close()
    }

    fun endWith(cause: Throwable) {
        inbox.close(cause = cause)
    }

    fun introduction(): Introduction = codec.decodeFirstFrame(frame = sent.first()).introduction

    fun messagesAfterIntroduction(): List<ConsumerMessage> =
        sent.drop(n = 1).map { frame -> codec.decodeConsumerMessage(frame = frame) }
}
