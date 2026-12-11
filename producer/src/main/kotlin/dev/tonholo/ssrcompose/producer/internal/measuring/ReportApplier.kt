package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement

/**
 * Applies what one hosted screen is told to the components of its [records], and tells [observer] what it had to
 * ignore. Not safe for concurrent use.
 */
internal class ReportApplier(
    private val records: ComponentRecords,
    private val observer: MeasuringObserver,
    private val rounds: MeasuringRounds? = null,
    private val window: SendWindow = SendWindow(),
) {
    /**
     * Takes [events] in order, laying out each component a report measured with its new size and slot spaces, at
     * [density], and opening the window for each acknowledgement. A component read before the measuring context rose to
     * [measuringContext] ignores a report.
     *
     * @return false when every report is applied to no component, no hold released or started, and the context did not
     * rise, so the screen need not be read again. An acknowledgement alone asks for no read.
     */
    fun apply(events: List<MeasuringEvent>, density: Density, measuringContext: Long): Boolean {
        val eventRead = events.map { event ->
            when (event) {
                is MeasuringEvent.Reported ->
                    applyReport(report = event, density = density, measuringContext = measuringContext)
                is MeasuringEvent.FoldedRevisions -> applyFoldedRevisions(revisions = event.revisions)
                is MeasuringEvent.Applied -> {
                    window.applied(revision = event.revision)
                    false
                }
                MeasuringEvent.ContextChanged -> {
                    rounds?.reset()
                    true
                }
            }
        }.any { needsARead -> needsARead }
        val released = rounds?.releaseIfDue(records = records, measuringContext = measuringContext) == true
        return eventRead || released
    }

    private fun applyFoldedRevisions(revisions: List<Long>): Boolean {
        if (rounds == null) return false
        var reachedLimit = false
        if (rounds.isHolding) {
            rounds.touchHold()
        } else {
            val wasPending = records.pending(holding = false)
            val allHadReport = records.allHaveReport
            for (revision in revisions) {
                if (rounds.isHolding) break
                val reached = rounds.countRoundIfEligible(
                    revision = revision,
                    wasPending = wasPending,
                    allHadReport = allHadReport,
                    deepestNesting = records.deepestNesting,
                )
                if (reached) {
                    reachedLimit = true
                }
            }
        }
        return reachedLimit
    }

    private fun applyReport(report: MeasuringEvent.Reported, density: Density, measuringContext: Long): Boolean {
        val wasHolding = rounds?.isHolding == true
        val wasPending = records.pending(holding = false)
        val allHadReport = records.allHaveReport
        if (wasHolding) rounds.touchHold()
        val tooLargeIds = HashSet<Int>()
        val unknownIds = HashSet<Int>()
        val outcomes = Snapshot.withMutableSnapshot {
            report.components.mapTo(destination = HashSet()) { measurement ->
                val measurementRevision = report.revisionsById[measurement.id] ?: report.revision
                val inPixels = measurement.toHoleMeasurementOrNull(density = density)
                val outcome = applyOne(
                    id = measurement.id,
                    inPixels = inPixels,
                    revision = measurementRevision,
                    measuringContext = measuringContext,
                    holding = wasHolding,
                )
                if (outcome == MeasurementOutcome.MeasurementTooLarge) tooLargeIds.add(element = measurement.id)
                if (outcome == MeasurementOutcome.UnknownComponent && measurementRevision == records.latestRevision) {
                    unknownIds.add(element = measurement.id)
                }
                outcome
            }
        }
        notifyObservers(report = report, outcomes = outcomes, tooLargeIds = tooLargeIds, unknownIds = unknownIds)
        val hasComponentOutcome =
            MeasurementOutcome.Applied in outcomes || MeasurementOutcome.Stale in outcomes
        val reachedLimit = if (!wasHolding && rounds != null && hasComponentOutcome) {
            rounds.countRoundIfEligible(
                revision = report.revision,
                wasPending = wasPending,
                allHadReport = allHadReport,
                deepestNesting = records.deepestNesting,
            )
        } else {
            false
        }
        return MeasurementOutcome.Applied in outcomes || reachedLimit
    }

    private fun notifyObservers(
        report: MeasuringEvent.Reported,
        outcomes: Set<MeasurementOutcome>,
        tooLargeIds: Set<Int>,
        unknownIds: Set<Int>,
    ) {
        if (MeasurementOutcome.MeasurementTooLarge in outcomes) {
            val extra = maxExtraCalls(extraCallsById = report.extraCallsById, ids = tooLargeIds)
            repeat(times = 1 + extra) { observer.onMeasurementTooLarge() }
        }
        if (unknownIds.isNotEmpty()) {
            val extra = maxExtraCalls(extraCallsById = report.extraCallsById, ids = unknownIds)
            repeat(times = 1 + extra) { observer.onUnknownComponent() }
        }
    }

    private fun maxExtraCalls(extraCallsById: Map<Int, Int>, ids: Set<Int>): Int =
        if (extraCallsById.isEmpty()) 0 else ids.maxOfOrNull { id -> extraCallsById[id] ?: 0 } ?: 0

    private fun applyOne(
        id: Int,
        inPixels: HoleMeasurement?,
        revision: Long,
        measuringContext: Long,
        holding: Boolean,
    ): MeasurementOutcome {
        val record = records[id]
        return when {
            inPixels == null -> MeasurementOutcome.MeasurementTooLarge
            record == null -> MeasurementOutcome.UnknownComponent
            holding && record.hasAnyReport -> {
                rounds?.hold(
                    id = id,
                    revision = revision,
                    measurement = inPixels,
                    givenSlots = record.input.slots.keys,
                )
                MeasurementOutcome.Held
            }
            else -> {
                val applied = record.report(
                    revision = revision,
                    measuringContext = measuringContext,
                    measurement = inPixels,
                )
                if (applied) MeasurementOutcome.Applied else MeasurementOutcome.Stale
            }
        }
    }
}
