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
) {
    /**
     * Takes [events] in order, laying out each component a report measured with its new size and slot spaces, at
     * [density]. A component read before the measuring context rose to [measuringContext] ignores a report.
     *
     * @return false when every report is applied to no component, no hold released or started, and the context did not
     * rise, so the screen need not be read again.
     */
    fun apply(events: List<MeasuringEvent>, density: Density, measuringContext: Long): Boolean {
        val eventRead = events.map { event ->
            when (event) {
                is MeasuringEvent.Reported ->
                    applyReport(report = event, density = density, measuringContext = measuringContext)
                MeasuringEvent.ContextChanged -> {
                    rounds?.reset()
                    true
                }
            }
        }.any { needsARead -> needsARead }
        val released = rounds?.releaseIfDue(records = records, measuringContext = measuringContext) == true
        return eventRead || released
    }

    private fun applyReport(report: MeasuringEvent.Reported, density: Density, measuringContext: Long): Boolean {
        val wasHolding = rounds?.isHolding == true
        val wasPending = records.pending(holding = false)
        val allHadReport = records.allHaveReport
        if (wasHolding) rounds.touchHold()
        val outcomes = Snapshot.withMutableSnapshot {
            report.components.mapTo(destination = HashSet()) { measurement ->
                val inPixels = measurement.toHoleMeasurementOrNull(density = density)
                applyOne(
                    id = measurement.id,
                    inPixels = inPixels,
                    revision = report.revision,
                    measuringContext = measuringContext,
                    holding = wasHolding,
                )
            }
        }
        if (MeasurementOutcome.MeasurementTooLarge in outcomes) observer.onMeasurementTooLarge()
        if (MeasurementOutcome.UnknownComponent in outcomes && report.revision == records.latestRevision) {
            observer.onUnknownComponent()
        }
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
