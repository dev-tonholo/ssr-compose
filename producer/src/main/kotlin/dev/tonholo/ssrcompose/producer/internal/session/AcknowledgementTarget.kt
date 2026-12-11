package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage

/** What takes the device's acknowledgements of frames for a conversation. */
internal fun interface AcknowledgementTarget {
    fun applied(message: ConsumerMessage.ScreenApplied)
}
