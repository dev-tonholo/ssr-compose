package dev.tonholo.ssrcompose.contracttests

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.FakeDeviceDocuments
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** What the producer's end of a connection saw, in the order it saw it. */
internal sealed interface Exchange {
    val revision: Long

    data class ScreenSent(override val revision: Long) : Exchange

    data class MeasuredReceived(override val revision: Long) : Exchange

    data class AppliedReceived(override val revision: Long) : Exchange
}

/**
 * Wraps the producer's end of a connection and records each screen it sends and each reply it receives. A patch is
 * recorded as the whole screen it gives. A screen is recorded and sent once [beforeSend] returns.
 */
internal class RecordingConnection(
    private val delegate: Connection,
    private val codec: MessageCodec = CODEC,
    private val beforeSend: suspend (ProducerMessage.Screen) -> Unit = {},
) : Connection by delegate {
    private val documents = FakeDeviceDocuments()
    private val recordedExchanges = MutableStateFlow(value = emptyList<Exchange>())
    private val sentScreens = MutableStateFlow(value = emptyList<ProducerMessage.Screen>())
    private val receivedApplied = MutableStateFlow(value = emptyList<ConsumerMessage.ScreenApplied>())
    private val producerFrames = MutableStateFlow(value = emptyList<ByteArray>())
    private val appFrames = MutableStateFlow(value = emptyList<ByteArray>())

    /** The exchanges so far. The other lists already hold a message when its exchange shows here. */
    val recorded: StateFlow<List<Exchange>> = recordedExchanges.asStateFlow()
    val exchanges: List<Exchange> get() = recorded.value
    val screens: List<ProducerMessage.Screen> get() = sentScreens.value
    val applied: List<ConsumerMessage.ScreenApplied> get() = receivedApplied.value

    /** The frames the producer sent, and the frames it got from the app, as they were on the wire. */
    val sentFrames: List<ByteArray> get() = producerFrames.value
    val receivedFrames: List<ByteArray> get() = appFrames.value

    /** Suspends until [exchange] is recorded. The producer records on its own threads. */
    suspend fun awaitRecorded(exchange: Exchange) {
        recorded.first { exchange in it }
    }

    override val incoming: Flow<ByteArray> = delegate.incoming.onEach { frame ->
        appFrames.update { frames -> frames + frame }
        when (val message = decodeOrNull(frame = frame)) {
            is ConsumerMessage.ComponentMeasured ->
                record(exchange = Exchange.MeasuredReceived(revision = message.revision))
            is ConsumerMessage.ScreenApplied -> {
                documents.answered(revision = message.revision, isShown = message.shown)
                receivedApplied.update { applied -> applied + message }
                record(exchange = Exchange.AppliedReceived(revision = message.revision))
            }
            else -> Unit
        }
    }

    override suspend fun send(frame: ByteArray) {
        producerFrames.update { frames -> frames + frame }
        val screen = when (val message = decodeSentOrNull(frame = frame)) {
            is ProducerMessage.Screen -> documents.received(screen = message)
            is ProducerMessage.ScreenPatch -> documents.received(patch = message)
            else -> null
        }
        if (screen != null) {
            beforeSend(screen)
            sentScreens.update { screens -> screens + screen }
            record(exchange = Exchange.ScreenSent(revision = screen.revision))
        }
        delegate.send(frame = frame)
    }

    private fun record(exchange: Exchange) = recordedExchanges.update { it + exchange }

    private fun decodeSentOrNull(frame: ByteArray): ProducerMessage? = try {
        codec.decodeProducerMessage(frame = frame)
    } catch (_: MessageDecodingException) {
        null
    }

    private fun decodeOrNull(frame: ByteArray): ConsumerMessage? = try {
        codec.decodeConsumerMessage(frame = frame)
    } catch (_: MessageDecodingException) {
        null
    }
}

/** The screens that the app says it showed. */
internal fun RecordingConnection.shownScreens(): List<ProducerMessage.Screen> {
    val shown = applied.filter { reply -> reply.shown }.mapTo(destination = HashSet()) { reply -> reply.revision }
    return screens.filter { screen -> screen.revision in shown }
}
