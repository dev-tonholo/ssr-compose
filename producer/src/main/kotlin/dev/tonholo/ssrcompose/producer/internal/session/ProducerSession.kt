package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.Admission
import dev.tonholo.ssrcompose.producer.internal.admission.AdmissionResult
import dev.tonholo.ssrcompose.producer.internal.reason.ReasonTexts
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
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
    private val screens: ScreenRegistry,
    private val fontVersions: Set<FontBundleVersion>,
    private val events: MutableSharedFlow<ProducerEvent>,
    private val environment: ProducerEnvironment,
    private val limits: ProducerLimits,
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
                val frame = refusalCodec.encode(message = refusal(kind = result.kind))
                connection.sendLast(frame = frame, incoming = incoming)
            }
            is AdmissionResult.Admitted -> Conversation(
                connection = connection,
                setup = ConversationSetup(
                    admitted = result,
                    screens = screens,
                    fontVersions = fontVersions,
                    limits = limits,
                ),
                events = events,
                environment = environment,
            ).run(incoming = incoming)
        }
    }
}

/** The answer that refuses a session with [kind]. */
internal fun refusal(kind: RefusalKind): ProducerMessage.Answered = ProducerMessage.Answered(
    answer = Answer.Refused(kind = kind, reason = ReasonTexts.refusal(kind = kind)),
)

/**
 * Sends [frame] as the last message of a session, after the [earlier] send has left, and ignores what still arrives.
 * Returns when the frame has left or the input has ended.
 */
internal suspend fun Connection.sendLast(
    frame: ByteArray,
    incoming: ReceiveChannel<ByteArray>,
    earlier: Job? = null,
): Unit = coroutineScope {
    val sending = async(start = CoroutineStart.UNDISPATCHED) {
        earlier?.join()
        send(frame = frame)
    }
    val reading = async { for (ignored in incoming) continue }
    try {
        select<Unit> {
            sending.onAwait { }
            reading.onAwait { }
        }
    } finally {
        sending.cancel()
        reading.cancel()
    }
}
