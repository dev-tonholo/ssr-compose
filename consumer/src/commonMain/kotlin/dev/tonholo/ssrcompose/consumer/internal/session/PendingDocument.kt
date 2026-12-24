package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges

/**
 * A document that is not shown yet, with the [revision] its `Screen` or `ScreenPatch` message carried.
 * [confirmed] is what the state shows once the document is confirmed, prepared with it. [fonts] are the app's fonts
 * of the version its `Screen`, or the one its patches started from, named. [changedIds] are the components that
 * differ from the document on screen.
 */
internal data class PendingDocument(
    val revision: Long,
    val applied: AppliedDocument,
    val changes: DocumentChanges,
    val confirmed: AppliedDocument,
    val fonts: AppFonts? = null,
    val changedIds: Set<Int>,
) {
    val document get() = applied.document

    /** Stands for this document without holding it. */
    val measureKey = Any()
}
