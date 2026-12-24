package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer

/**
 * Messages from the producer to the consumer.
 * On the wire an [Answered] shows as `Accepted` or `Refused`, at the same level as the other messages.
 */
@InternalSsrComposeApi
public sealed interface ProducerMessage {
    public data class Answered(val answer: Answer) : ProducerMessage

    /**
     * The screen called [screen] as [content]. [revision] rises with each `Screen` of a session.
     * A [pending] document still waits for app components to be measured and is not shown.
     * [fontVersion] is the font version it was laid out with, or null for none.
     */
    public data class Screen(
        val screen: String,
        val revision: Long,
        val pending: Boolean,
        val fontVersion: FontBundleVersion? = null,
        val content: ScreenDocument,
    ) : ProducerMessage

    /**
     * What changed from the document of [base] to that of [revision], in place of a [Screen].
     * [pending] is that of the document that results.
     */
    public data class ScreenPatch(
        val revision: Long,
        val base: Long,
        val pending: Boolean,
        val content: DocumentPatch,
    ) : ProducerMessage

    public data class ScreenUnavailable(val screen: String, val reason: String) : ProducerMessage
}
