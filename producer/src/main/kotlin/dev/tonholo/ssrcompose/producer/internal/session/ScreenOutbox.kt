package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** Turns the open screen's documents into frames, and matches the device's answers to them. */
internal class ScreenOutbox(codec: MessageCodec, documentBytes: Int, private val measurements: Measurements) {
    private val encoding = ScreenEncoding(codec = codec, documentBytes = documentBytes)
    private val held = HeldDocument()
    private var waitingWhole: ScreenFrame.Sent? = null

    /** [frame] of the screen called [name]. The caller sends it unless it is refused. */
    fun encode(name: String, frame: ScreenFrame.Sent): EncodedScreen {
        val encoded = encodeAndHold(name = name, frame = frame, base = held.base)
        if (encoded is EncodedScreen.Sendable) measurements.sending(frame = frame)
        return encoded
    }

    /**
     * The whole screen called [name] that follows a patch the device could not use, or null when none waits. It has
     * the revision and the components of that patch, so the measurements already know it.
     */
    fun encodeWaiting(name: String): EncodedScreen? {
        val frame = waitingWhole ?: return null
        waitingWhole = null
        return encodeAndHold(name = name, frame = frame, base = null)
    }

    fun patchNotApplied(message: ConsumerMessage.PatchNotApplied) {
        if (!measurements.awaits(revision = message.revision)) return
        held.patchNotApplied()?.let { frame -> waitingWhole = frame }
    }

    fun applied(screen: AcknowledgementTarget?, message: ConsumerMessage.ScreenApplied) {
        if (measurements.applied(screen = screen, message = message)) held.acknowledged(shown = message.shown)
    }

    fun openingScreen() {
        measurements.openingScreen()
        forget()
    }

    /** The screen was refused. */
    fun clearScreen() {
        measurements.clearScreen()
        forget()
    }

    private fun encodeAndHold(name: String, frame: ScreenFrame.Sent, base: HeldScreen?): EncodedScreen {
        val encoded = encoding.encode(name = name, frame = frame, base = base)
        if (encoded is EncodedScreen.Sendable) held.sent(screen = encoded)
        return encoded
    }

    private fun forget() {
        held.clear()
        waitingWhole = null
    }
}
