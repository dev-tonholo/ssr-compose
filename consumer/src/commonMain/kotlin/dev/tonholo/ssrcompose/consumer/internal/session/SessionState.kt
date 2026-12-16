package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges

/** What a [ConsumerSession] can show at a given moment. */
internal sealed interface SessionState {
    data object Connecting : SessionState

    /** A screen from the producer, with the [revision] its `Screen` message carried. */
    data class Showing(val revision: Long, val applied: AppliedDocument, val changes: DocumentChanges) : SessionState {
        val document get() = applied.document
    }

    data class Problem(val problem: ScreenProblem) : SessionState
}
