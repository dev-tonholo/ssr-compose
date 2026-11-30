package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason

/**
 * What a live screen has to send after a change: a document with its revision, or why it cannot be sent.
 */
internal sealed interface ScreenFrame {
    /** [pending] is true while an app component the document shows has no report for what it shows now. */
    data class Sent(val revision: Long, val document: ScreenDocument, val pending: Boolean) : ScreenFrame

    data class NotSendable(val reason: NotSendableReason) : ScreenFrame
}
