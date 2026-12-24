package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges
import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The shown [state], the [pending] document and the reports about the latest of the two.
 * They live on the main thread, so they have one owner and need no locks.
 */
@MainThread
internal class SessionDocuments(
    clock: TimeSource = TimeSource.Monotonic,
    val stateLed: StateLedMeasurementState = StateLedMeasurementState(),
    private val switches: PendingSwitches = PendingSwitches(),
) {
    val state: StateFlow<SessionState>
        field = MutableStateFlow<SessionState>(SessionState.Connecting)

    val pending: StateFlow<PendingDocument?>
        field = MutableStateFlow<PendingDocument?>(null)

    /** Counts what the session was told to hold, so a request can say which answer it was made for. */
    var answers = 0L
        private set

    private val reports = ReportQueue(clock = clock)
    val viewport: ViewportReports get() = reports.viewport
    private val handledFrames = HandledFrames()
    private val sentSizes = SentSizes(stateLed = stateLed)
    private var pendingChanges: DocumentChanges? = null
    private var confirmedRevision: Long? = null

    val held: AppliedDocument?
        get() = pending.value?.applied ?: (state.value as? SessionState.Showing)?.applied

    /** Tells whether the problem on screen may be retried: no newer document is still waiting for an answer. */
    val offersRetry: Boolean
        get() = state.value is SessionState.Problem && handledFrames.unansweredRevision == null

    private val latestRevision: Long?
        get() = pending.value?.revision ?: (state.value as? SessionState.Showing)?.revision

    /**
     * Drops the pending document, publishes [next], then drops the waiting reports, the acknowledgement and a waiting
     * `PatchNotApplied`. With [keepAcknowledgement], the acknowledgement and `PatchNotApplied` stay, and so do the
     * reports the acknowledgement waits behind. A shown [next] is the frame to wait for; anything else gives up the
     * wait. [isPatched] says that a patch made [next].
     */
    fun replace(next: SessionState, keepAcknowledgement: Boolean = false, isPatched: Boolean = false) {
        if (next !is SessionState.Connecting) answers++
        val shown = (next as? SessionState.Showing)?.let { showing ->
            val changes = if (isPatched) {
                showing.changes.countedFromShown(
                    declined = pendingChanges,
                    aside = pending.value?.applied,
                    patched = showing.applied,
                )
            } else {
                pendingChanges?.plus(showing.changes) ?: showing.changes
            }
            showing.copy(changes = changes)
        }
        when (shown) {
            null -> stateLed.components.clear()
            else -> {
                stateLed.components.forget(leftIds = shown.changes.leftComponentIds)
                switches.keepOnly(switchers = shown.applied.switcherIds)
            }
        }
        pendingChanges = null
        confirmedRevision = null
        pending.update { null }
        state.update { shown ?: next }
        clearReports(keepAcknowledgement = keepAcknowledgement)
        when (next) {
            is SessionState.Showing -> handledFrames.expect(revision = next.revision)
            is SessionState.Connecting, is SessionState.Problem -> handledFrames.abandon()
        }
    }

    /**
     * Replaces the documents with [problem] while the conversation goes on. The frame that was still waiting to be
     * handled is acknowledged as not shown, and an acknowledgement still waiting to be sent is kept, with the reports
     * it waits behind.
     */
    fun replaceWithProblem(problem: SessionState.Problem) {
        handledFrames.unansweredRevision?.let { revision -> reports.acknowledge(revision = revision, shown = false) }
        replace(next = problem, keepAcknowledgement = true)
    }

    /**
     * Keeps [document] aside, as the frame to wait for, and drops the waiting reports, the acknowledgement and a
     * waiting `PatchNotApplied`, leaving the state as it is. It publishes the document last, so a collector that
     * resumes at once can report on it and confirm it. [isPatched] says that a patch made it.
     */
    fun holdAside(document: PendingDocument, isPatched: Boolean = false) {
        answers++
        val aside = if (isPatched) {
            val changes = document.changes.countedFromShown(
                declined = pendingChanges,
                aside = pending.value?.applied,
                patched = document.applied,
            )
            document.copy(changes = changes)
        } else {
            document
        }
        pendingChanges = if (isPatched) aside.changes else pendingChanges?.plus(aside.changes) ?: aside.changes
        confirmedRevision = null
        clearReports()
        handledFrames.expect(revision = document.revision)
        pending.update { aside }
    }

    /** Promotes [revision] from pending to shown. Does nothing if it is no longer pending or was already answered. */
    fun confirm(revision: Long) {
        val confirmedPending = pending.value?.takeIf {
            it.revision == revision && handledFrames.unansweredRevision == revision
        } ?: return
        val shown = SessionState.Showing(
            revision = revision,
            applied = confirmedPending.confirmed,
            changes = pendingChanges ?: confirmedPending.changes,
            builtBytes = confirmedPending.builtBytes,
            fonts = confirmedPending.fonts,
        )
        stateLed.components.forget(leftIds = shown.changes.leftComponentIds)
        switches.keepOnly(switchers = shown.applied.switcherIds)
        pendingChanges = null
        confirmedRevision = revision
        sentSizes.confirm(components = reports.confirmWaiting(revision = revision))
        pending.update { null }
        state.update { shown }
    }

    /**
     * Says the screen is done with [revision], and whether it [shown] it, and queues the acknowledgement for it
     * before the wait ends. Another revision, or one already answered, is ignored.
     */
    fun handled(revision: Long, shown: Boolean) {
        if (handledFrames.unansweredRevision != revision) return
        reports.acknowledge(revision = revision, shown = shown)
        handledFrames.answer(revision = revision, shown = shown)
    }

    /**
     * Waits until the screen is done with [revision], and returns whether it showed it, or null when the frame
     * stopped being held first. A frame that was not shown also waits until its reports are sent.
     */
    suspend fun awaitHandled(revision: Long): Boolean? {
        val shown = handledFrames.await(revision = revision)
        if (shown == false) reports.awaitSent()
        return shown
    }

    /** Queues the answer to the patch of [revision] that was not applied. Nothing else changes. */
    fun refusePatch(revision: Long) {
        reports.refusal.put(revision = revision)
    }

    /** Queues [components] when [revision] is the pending one, or the shown one when nothing is pending. */
    fun report(revision: Long, components: List<Measurement>) {
        if (revision != latestRevision) return
        sentSizes.queue(components = components)
        reports.add(revision = revision, components = components)
    }

    /**
     * Sends the queued reports and acknowledgements with [send], paced, until cancelled. [waitingContext] is where an
     * acknowledgement waits to leave.
     */
    suspend fun sendReports(
        waitingContext: CoroutineContext = EmptyCoroutineContext,
        send: suspend (ConsumerMessage) -> Unit,
    ): Nothing =
        reports.sendPaced(
            isPending = { revision ->
                pending.value?.revision == revision ||
                    (revision == confirmedRevision && revision == handledFrames.unansweredRevision)
            },
            isCurrent = { revision -> latestRevision == revision },
            waitingContext = waitingContext,
            send = { message ->
                if (message is ConsumerMessage.ComponentMeasured) sentSizes.send(components = message.components)
                send(message)
            },
        )

    private fun clearReports(keepAcknowledgement: Boolean = false) {
        sentSizes.clear()
        if (keepAcknowledgement) reports.clearKeepingAcknowledgement() else reports.clear()
    }

    fun isHolding(revision: Long): Boolean =
        (state.value as? SessionState.Showing)?.revision == revision || pending.value?.revision == revision
}

/**
 * The changes of a document a patch made. They count from the shown one, so those of declined documents stay out.
 * A component that only a declined document had still counts as left, so that it is forgotten.
 */
private fun DocumentChanges.countedFromShown(
    declined: DocumentChanges?,
    aside: AppliedDocument?,
    patched: AppliedDocument,
): DocumentChanges {
    val leftDeclined = declined?.leftComponentIds.orEmpty() + aside?.componentsById?.keys.orEmpty()
    return copy(leftComponentIds = leftComponentIds + (leftDeclined - patched.componentsById.keys))
}
