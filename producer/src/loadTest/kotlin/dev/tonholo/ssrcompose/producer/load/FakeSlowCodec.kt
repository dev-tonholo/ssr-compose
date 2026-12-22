package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.time.Duration

/** The JSON codec, which adds [decoding] to [clock] for each frame of the producer it reads. */
internal class FakeSlowCodec(
    private val clock: FakeClock,
    private val decoding: Duration,
    private val delegate: MessageCodec = MessageCodec.json(),
) : MessageCodec by delegate {
    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage {
        clock.held += decoding
        return delegate.decodeProducerMessage(frame = frame)
    }
}
