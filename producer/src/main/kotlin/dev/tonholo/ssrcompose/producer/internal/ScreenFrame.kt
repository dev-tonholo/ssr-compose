package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason

/**
 * What a live screen has to send after a change: a document with its revision, why it cannot be sent, or a component
 * from another catalog version.
 */
internal sealed interface ScreenFrame {
    /**
     * [pending] is true while an app component the document shows has no report for what it shows now. [fontVersion]
     * is the font version the document was laid out with, or null for none.
     */
    data class Sent(
        val revision: Long,
        val document: ScreenDocument,
        val pending: Boolean,
        val fontVersion: FontBundleVersion?,
    ) : ScreenFrame

    data class NotSendable(val reason: NotSendableReason, val detail: String? = null) : ScreenFrame

    data class OtherCatalog(val component: String, val bridge: CatalogVersion) : ScreenFrame
}
