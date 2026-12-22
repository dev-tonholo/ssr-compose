package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val HOLD_DURATION = 1.seconds

/**
 * Tracks measuring rounds for one hosted screen and holds reports once the round limit is reached until the screen
 * has been quiet for one second, a new change starts or its measuring context changes. Not safe for concurrent use.
 */
internal class MeasuringRounds(
    private val limitOffset: Int,
    private val clock: TimeSource,
    private val observer: MeasuringObserver,
) {
    private data class HeldMeasurement(val revision: Long, val measurement: Measurement)

    private var rounds: Int = 0
    private var lastCountedRevision: Long? = null
    private var lastReportAt: TimeMark? = null
    private val held = LinkedHashMap<Int, HeldMeasurement>()

    /** Whether the screen is currently holding reports after hitting the round limit. */
    var isHolding: Boolean = false
        private set

    /** Whether a report is currently held for component [id]. */
    fun isHeld(id: Int): Boolean = id in held

    /** Slot names currently held for component [id], or null when none is held. */
    fun heldSlots(id: Int): Set<String>? = held[id]?.measurement?.slots?.keys

    /** Resets the round count, ends any active hold, and discards held reports. */
    fun reset() {
        rounds = 0
        isHolding = false
        lastReportAt = null
        held.clear()
    }

    /** Resets the round count outside a hold. */
    fun onFrameShown() {
        if (!isHolding) rounds = 0
    }

    /** Drops held reports for components that left [records] and slot spaces for slots no longer given. */
    fun pruneHeld(records: ComponentRecords) {
        if (held.isEmpty()) return
        val iterator = held.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val record = records[entry.key]
            if (record == null) {
                iterator.remove()
            } else {
                val filteredSlots = entry.value.measurement.slots.filterKeys { name -> name in record.input.slots }
                if (filteredSlots.size != entry.value.measurement.slots.size) {
                    entry.setValue(
                        entry.value.copy(measurement = entry.value.measurement.copy(slots = filteredSlots)),
                    )
                }
            }
        }
    }

    /** Records that a report arrived while holding, resetting the quiet-period timer. */
    fun touchHold() {
        lastReportAt = clock.markNow()
    }

    /**
     * Merges [measurement] for component [id] into the held reports, keeping only [givenSlots] and the latest
     * revision.
     */
    fun hold(id: Int, revision: Long, measurement: Measurement, givenSlots: Set<String>) {
        val existing = held[id]
        if (existing != null && revision < existing.revision) return
        val filtered = measurement.copy(slots = measurement.slots.filterKeys { name -> name in givenSlots })
        held[id] = HeldMeasurement(revision = revision, measurement = filtered)
    }

    /**
     * Counts [revision] as one round when the screen was pending, every component already had an applied report, and
     * [revision] is later than the last counted revision.
     *
     * @return true when this round reached the limit and started the hold.
     */
    fun countRoundIfEligible(
        revision: Long,
        wasPending: Boolean,
        allHadReport: Boolean,
        deepestNesting: Int,
    ): Boolean {
        val previous = lastCountedRevision
        val isEligible = wasPending && allHadReport && (previous == null || revision > previous)
        if (!isEligible) return false
        lastCountedRevision = revision
        rounds++
        val reached = rounds >= deepestNesting + limitOffset
        if (reached) {
            isHolding = true
            lastReportAt = clock.markNow()
            observer.onLayoutNotSettled()
        }
        return reached
    }

    /** Time left until the hold releases, or null when not holding. */
    fun untilRelease(): Duration? = if (!isHolding) {
        null
    } else {
        val remaining = lastReportAt?.let { mark -> HOLD_DURATION - mark.elapsedNow() } ?: Duration.ZERO
        if (remaining <= Duration.ZERO) Duration.ZERO else remaining
    }

    /**
     * Releases the hold and applies all held reports in one snapshot when the quiet period has elapsed.
     *
     * @return true when the hold released and the screen must be read again.
     */
    fun releaseIfDue(records: ComponentRecords, measuringContext: Long): Boolean {
        if (untilRelease() != Duration.ZERO) return false
        startNewChange(records = records, measuringContext = measuringContext)
        return true
    }

    /** Starts the round count again, ends a hold and applies all held reports in one snapshot. */
    fun startNewChange(records: ComponentRecords, measuringContext: Long) {
        isHolding = false
        rounds = 0
        lastReportAt = null
        val toApply = held.entries.toList()
        held.clear()
        if (toApply.isNotEmpty()) {
            Snapshot.withMutableSnapshot {
                toApply.forEach { [id, entry] ->
                    records[id]?.report(
                        revision = entry.revision,
                        measuringContext = measuringContext,
                        measurement = entry.measurement,
                    )
                }
            }
        }
    }
}
