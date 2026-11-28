package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** What a [ConsumerSession] can show at a given moment. */
internal sealed interface SessionState {
    data object Connecting : SessionState

    /** A screen from the producer, with the [revision] its `Screen` message carried. */
    data class Showing(val revision: Long, val document: ScreenDocument) : SessionState

    data class Problem(val problem: ScreenProblem) : SessionState
}
