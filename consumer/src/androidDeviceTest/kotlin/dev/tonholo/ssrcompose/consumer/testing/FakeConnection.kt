package dev.tonholo.ssrcompose.consumer.testing

import android.os.Looper
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Answers like a producer: it accepts or refuses the introduction and sends [document] for each `OpenScreen`. */
class FakeConnection(
    private val document: ScreenDocument,
    private val refusal: Answer.Refused? = null,
) : Connection {
    private val codec = MessageCodec.cbor()
    private val inbox = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private var introduced = false

    /** The device in the introduction, or null before one is decoded. */
    @Volatile
    var introducedDevice: DeviceContext? = null
        private set

    private val revisions = AtomicLong(0)

    @Volatile
    var closed = false
        private set

    private val mainSends = AtomicInteger(0)
    private val recordedMessages = CopyOnWriteArrayList<ConsumerMessage>()

    /** How many frames the session sent on the main thread. */
    val framesSentOnMain: Int get() = mainSends.get()

    /** The revision of the last document [show] sent, or 0 before the first. */
    val lastRevision: Long get() = revisions.get()

    /** Every consumer message decoded from [send], in the order sent. */
    val sentMessages: List<ConsumerMessage> get() = recordedMessages

    /** Runs before each [send] takes its frame, so a test can hold a message back. */
    @Volatile
    var beforeSend: suspend () -> Unit = {}

    override val incoming: Flow<ByteArray> = inbox.receiveAsFlow()

    /** Rejects a frame the codec cannot read by throwing its [MessageDecodingException]. */
    override suspend fun send(frame: ByteArray) {
        if (Looper.myLooper() == Looper.getMainLooper()) mainSends.incrementAndGet()
        beforeSend()
        if (introduced) {
            val decoded = codec.decodeConsumerMessage(frame = frame)
            recordedMessages += decoded
            answer(message = decoded)
        } else {
            introduce(firstFrame = frame)
        }
    }

    private fun introduce(firstFrame: ByteArray) {
        introducedDevice = codec.decodeFirstFrame(frame = firstFrame).introduction.device
        introduced = true
        val accepted = Answer.Accepted(contractVersion = codec.contractVersion)
        deliver(message = ProducerMessage.Answered(answer = refusal ?: accepted))
    }

    override fun close() {
        closed = true
        end()
    }

    /** Ends the conversation from the producer's side, as a dropped connection does. */
    fun end() {
        inbox.close()
    }

    fun deliver(message: ProducerMessage) {
        inbox.trySend(element = codec.encode(message = message))
    }

    /** Sends [document] as the next revision of [screen]. */
    @Synchronized
    fun show(document: ScreenDocument, screen: String = SCREEN, pending: Boolean = false) {
        val message = ProducerMessage.Screen(
            screen = screen,
            revision = revisions.incrementAndGet(),
            pending = pending,
            content = document,
        )
        deliver(message = message)
    }

    private fun answer(message: ConsumerMessage) {
        if (message is ConsumerMessage.OpenScreen) show(document = document, screen = message.screen)
    }
}
