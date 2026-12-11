package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import kotlinx.coroutines.CompletableDeferred

/**
 * Tracks the one frame the session waits on before it takes the next one. It lives on the main thread, with no locks.
 *
 * [expect] a revision, then [await] it. The screen answers with [answer], and anything that stops holding the frame
 * calls [abandon].
 */
@MainThread
internal class HandledFrames {
    private var expected: ExpectedFrame? = null

    /** The revision still waiting for an answer, or null when there is none. */
    val unansweredRevision: Long?
        get() = expected?.takeIf { frame -> !frame.outcome.isCompleted }?.revision

    /** Waits for [revision], and gives up on any frame that was still expected. */
    fun expect(revision: Long) {
        abandon()
        expected = ExpectedFrame(revision = revision)
    }

    /** Ends the wait for [revision] with whether it was [shown]. Another revision, or a second answer, is ignored. */
    fun answer(revision: Long, shown: Boolean) {
        expected?.takeIf { frame -> frame.revision == revision }?.outcome?.complete(value = shown)
    }

    /** Ends the wait with no answer. */
    fun abandon() {
        val abandoned = expected
        expected = null
        abandoned?.outcome?.complete(value = null)
    }

    /** Returns whether [revision] was shown, or null when it was abandoned or never expected. */
    suspend fun await(revision: Long): Boolean? =
        expected?.takeIf { frame -> frame.revision == revision }?.outcome?.await()

    private class ExpectedFrame(val revision: Long) {
        val outcome = CompletableDeferred<Boolean?>()
    }
}
