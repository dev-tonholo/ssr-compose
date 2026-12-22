package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges

/**
 * A document that is not shown yet, with the [revision] its `Screen` message carried.
 * [confirmed] is what the state shows once the document is confirmed, prepared with it.
 */
internal data class PendingDocument(
    val revision: Long,
    val applied: AppliedDocument,
    val changes: DocumentChanges,
    val confirmed: AppliedDocument,
) {
    val document get() = applied.document

    /** Stands for this document without holding it. */
    val measureKey = Any()
}
