package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The shown [state], the [pending] document and the reports about the latest of the two. Use it on the main thread. */
internal class SessionDocuments(
    clock: TimeSource = TimeSource.Monotonic,
    val stateLed: StateLedMeasurementState = StateLedMeasurementState(),
) {
    val state: StateFlow<SessionState>
        field = MutableStateFlow<SessionState>(SessionState.Connecting)

    val pending: StateFlow<PendingDocument?>
        field = MutableStateFlow<PendingDocument?>(null)

    private val reports = ReportQueue(clock = clock)
    private val queuedGenerations = HashMap<Int, Long>()

    private val latestRevision: Long?
        get() = pending.value?.revision ?: (state.value as? SessionState.Showing)?.revision

    /** Drops the pending document, publishes [next], then drops the waiting reports. */
    fun replace(next: SessionState) {
        stateLed.components.retain(document = (next as? SessionState.Showing)?.document)
        pending.update { null }
        state.update { next }
        clearReports()
    }

    /** Keeps [document] aside and drops the waiting reports, leaving the state as it is. */
    fun holdAside(document: PendingDocument) {
        pending.update { document }
        clearReports()
    }

    /** Queues [components] when [revision] is the pending one, or the shown one when nothing is pending. */
    fun report(revision: Long, components: List<Measurement>) {
        if (revision != latestRevision) return
        val generation = stateLed.generation()
        components.forEach { queuedGenerations[it.id] = generation }
        reports.add(revision = revision, components = components)
    }

    /** Sends the queued reports with [send], paced, until cancelled. */
    suspend fun sendReports(send: suspend (ConsumerMessage.ComponentMeasured) -> Unit): Nothing =
        reports.sendPaced(
            isPending = { revision -> pending.value?.revision == revision },
            isCurrent = { revision -> latestRevision == revision },
            send = { report ->
                for (measurement in report.components) {
                    val generation = checkNotNull(queuedGenerations.remove(key = measurement.id))
                    stateLed.components.sent(measurement = measurement, generation = generation)
                }
                send(report)
            },
        )

    private fun clearReports() {
        queuedGenerations.clear()
        reports.clear()
    }

    fun isHolding(revision: Long): Boolean = isShowing(revision = revision) || pending.value?.revision == revision

    private fun isShowing(revision: Long): Boolean =
        state.value.let { current -> current is SessionState.Showing && current.revision == revision }
}
