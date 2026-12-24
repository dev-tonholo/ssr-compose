package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** Turns the open screen's documents into frames, and matches the device's answers to them. */
internal class ScreenOutbox(codec: MessageCodec, documentBytes: Int, private val measurements: Measurements) {
    private val encoding = ScreenEncoding(codec = codec, documentBytes = documentBytes)
    private val held = HeldDocument()

    /** [frame] of the screen called [name]. The caller sends it unless it is refused. */
    fun encode(name: String, frame: ScreenFrame.Sent): EncodedScreen {
        val encoded = encoding.encode(name = name, frame = frame, base = held.base)
        if (encoded is EncodedScreen.Sendable) {
            held.sent(screen = encoded)
            measurements.sending(frame = frame)
        }
        return encoded
    }

    fun applied(screen: AcknowledgementTarget?, message: ConsumerMessage.ScreenApplied) {
        if (measurements.applied(screen = screen, message = message)) held.acknowledged(shown = message.shown)
    }

    fun openingScreen() {
        measurements.openingScreen()
        held.clear()
    }

    /** The screen was refused. */
    fun clearScreen() {
        measurements.clearScreen()
        held.clear()
    }
}
