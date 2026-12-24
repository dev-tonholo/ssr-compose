package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges
import dev.tonholo.ssrcompose.core.message.BuiltBytes

/** What a [ConsumerSession] can show at a given moment. */
internal sealed interface SessionState {
    data object Connecting : SessionState

    /**
     * A screen from the producer, with the [revision] its `Screen` or `ScreenPatch` message carried, drawn with the
     * app's [fonts] of the version its `Screen`, or the one its patches started from, named. [builtBytes] are the
     * bytes of those frames.
     */
    data class Showing(
        val revision: Long,
        val applied: AppliedDocument,
        val changes: DocumentChanges,
        val builtBytes: BuiltBytes,
        val fonts: AppFonts? = null,
    ) : SessionState {
        val document get() = applied.document
    }

    data class Problem(val problem: ScreenProblem) : SessionState
}
