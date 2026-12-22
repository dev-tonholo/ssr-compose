package dev.tonholo.ssrcompose.contracttests

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import java.util.Collections
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** What the producer's end of a connection saw, in the order it saw it. */
internal sealed interface Exchange {
    val revision: Long

    data class ScreenSent(override val revision: Long) : Exchange

    data class MeasuredReceived(override val revision: Long) : Exchange

    data class AppliedReceived(override val revision: Long) : Exchange
}

/** Wraps the producer's end of a connection and records each screen it sends and each reply it receives. */
internal class RecordingConnection(
    private val delegate: Connection,
    private val codec: MessageCodec = MessageCodec.json(),
) : Connection by delegate {
    private val recorded = Collections.synchronizedList(mutableListOf<Exchange>())

    val exchanges: List<Exchange> get() = synchronized(recorded) { recorded.toList() }

    private val sentScreens = MutableStateFlow(value = emptyList<ProducerMessage.Screen>())
    private val receivedApplied = MutableStateFlow(value = emptyList<ConsumerMessage.ScreenApplied>())

    val screens: List<ProducerMessage.Screen> get() = sentScreens.value
    val applied: List<ConsumerMessage.ScreenApplied> get() = receivedApplied.value

    override val incoming: Flow<ByteArray> = delegate.incoming.onEach { frame ->
        when (val message = decodeOrNull(frame = frame)) {
            is ConsumerMessage.ComponentMeasured -> recorded.add(Exchange.MeasuredReceived(revision = message.revision))
            is ConsumerMessage.ScreenApplied -> {
                recorded.add(Exchange.AppliedReceived(revision = message.revision))
                receivedApplied.update { applied -> applied + message }
            }
            else -> Unit
        }
    }

    override suspend fun send(frame: ByteArray) {
        val message = codec.decodeProducerMessage(frame = frame)
        if (message is ProducerMessage.Screen) {
            recorded.add(Exchange.ScreenSent(revision = message.revision))
            sentScreens.update { screens -> screens + message }
        }
        delegate.send(frame = frame)
    }

    private fun decodeOrNull(frame: ByteArray): ConsumerMessage? = try {
        codec.decodeConsumerMessage(frame = frame)
    } catch (_: MessageDecodingException) {
        null
    }
}
