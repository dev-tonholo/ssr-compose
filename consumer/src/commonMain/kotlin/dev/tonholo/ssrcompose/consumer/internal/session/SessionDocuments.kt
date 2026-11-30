package dev.tonholo.ssrcompose.consumer.internal.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** What a session shows in [state] and the document it holds aside in [pending]. Use it on the main thread. */
internal class SessionDocuments {
    val state: StateFlow<SessionState>
        field = MutableStateFlow<SessionState>(SessionState.Connecting)

    val pending: StateFlow<PendingDocument?>
        field = MutableStateFlow<PendingDocument?>(null)

    /** Drops the pending document, then publishes [next]. */
    fun replace(next: SessionState) {
        pending.update { null }
        state.update { next }
    }

    /** Keeps [document] aside, leaving the state as it is. */
    fun holdAside(document: PendingDocument) {
        pending.update { document }
    }

    fun isShowing(revision: Long): Boolean =
        state.value.let { current -> current is SessionState.Showing && current.revision == revision }

    fun isHolding(revision: Long): Boolean = isShowing(revision = revision) || pending.value?.revision == revision
}
