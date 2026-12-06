package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.Admission
import dev.tonholo.ssrcompose.producer.internal.admission.AdmissionResult
import dev.tonholo.ssrcompose.producer.internal.reason.ReasonTexts
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

/**
 * Runs one producer session over a [Connection], admitting the first frame and handling the accepted conversation.
 */
internal class ProducerSession(
    private val admission: Admission,
    private val events: MutableSharedFlow<ProducerEvent>,
    private val environment: ProducerEnvironment,
    private val refusalCodec: MessageCodec = MessageCodec.json(),
) {
    @OptIn(FlowPreview::class)
    suspend fun serve(connection: Connection) = withContext(context = environment.sessionContext) {
        val incoming = connection.incoming.buffer(capacity = Channel.RENDEZVOUS).produceIn(scope = this)
        try {
            runSession(connection = connection, incoming = incoming)
        } finally {
            incoming.cancel()
        }
    }

    private suspend fun runSession(connection: Connection, incoming: ReceiveChannel<ByteArray>) {
        val firstFrame = incoming.receiveCatching()
        firstFrame.exceptionOrNull()?.let { throw it }
        val frame = firstFrame.getOrNull() ?: return
        when (val result = admission.admit(firstFrame = frame)) {
            is AdmissionResult.Refusal -> {
                events.tryEmit(ProducerEvent.Refused(kind = result.kind, introduction = result.introduction))
                reply(
                    connection = connection,
                    incoming = incoming,
                    frame = refusalFrame(result = result),
                    codec = null,
                )
            }
            is AdmissionResult.Admitted -> reply(
                connection = connection,
                incoming = incoming,
                frame = result.codec.encode(
                    message = ProducerMessage.Answered(
                        answer = Answer.Accepted(contractVersion = result.codec.contractVersion),
                    ),
                ),
                codec = result.codec,
            )
        }
    }

    private fun refusalFrame(result: AdmissionResult.Refusal): ByteArray {
        val message = ProducerMessage.Answered(
            answer = Answer.Refused(kind = result.kind, reason = ReasonTexts.refusal(kind = result.kind)),
        )
        return refusalCodec.encode(message = message)
    }

    private suspend fun reply(
        connection: Connection,
        incoming: ReceiveChannel<ByteArray>,
        frame: ByteArray,
        codec: MessageCodec?,
    ): Unit = coroutineScope {
        val sending = async(start = CoroutineStart.UNDISPATCHED) { connection.send(frame = frame) }
        val reading = async {
            for (received in incoming) {
                if (codec != null) dropUnreadableFrame(codec = codec, frame = received)
            }
        }
        try {
            val sent = select {
                sending.onAwait { true }
                reading.onAwait { false }
            }
            if (sent && codec != null) reading.await()
        } finally {
            sending.cancel()
            reading.cancel()
        }
    }

    private fun dropUnreadableFrame(codec: MessageCodec, frame: ByteArray) {
        try {
            codec.decodeConsumerMessage(frame = frame)
        } catch (_: MessageDecodingException) {
        }
    }
}
