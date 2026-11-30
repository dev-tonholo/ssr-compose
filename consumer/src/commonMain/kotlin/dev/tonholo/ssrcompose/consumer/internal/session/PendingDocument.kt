package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** A document that is not shown yet, with the [revision] its `Screen` message carried. */
internal data class PendingDocument(val revision: Long, val document: ScreenDocument)
