package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement

/**
 * Applies what one hosted screen is told to the components of its [records], and tells [observer] what it had to
 * ignore. Not safe for concurrent use.
 */
internal class ReportApplier(private val records: ComponentRecords, private val observer: MeasuringObserver) {
    /**
     * Takes [events] in order, laying out each component a report measured with its new size and slot spaces, at
     * [density]. A component read before the measuring context rose to [measuringContext] ignores a report.
     *
     * @return false when every report is applied to no component and the context did not rise, so the screen need not
     * be read again.
     */
    fun apply(events: List<MeasuringEvent>, density: Density, measuringContext: Long): Boolean =
        events.map { event ->
            when (event) {
                is MeasuringEvent.Reported ->
                    applyReport(report = event, density = density, measuringContext = measuringContext)
                MeasuringEvent.ContextChanged -> true
            }
        }.any { needsARead -> needsARead }

    private fun applyReport(report: MeasuringEvent.Reported, density: Density, measuringContext: Long): Boolean {
        val outcomes = Snapshot.withMutableSnapshot {
            report.components.mapTo(destination = HashSet()) { measurement ->
                val inPixels = measurement.toHoleMeasurementOrNull(density = density)
                applyOne(
                    id = measurement.id,
                    inPixels = inPixels,
                    revision = report.revision,
                    measuringContext = measuringContext,
                )
            }
        }
        if (MeasurementOutcome.MeasurementTooLarge in outcomes) observer.onMeasurementTooLarge()
        if (MeasurementOutcome.UnknownComponent in outcomes && report.revision == records.latestRevision) {
            observer.onUnknownComponent()
        }
        return MeasurementOutcome.Applied in outcomes
    }

    private fun applyOne(
        id: Int,
        inPixels: HoleMeasurement?,
        revision: Long,
        measuringContext: Long,
    ): MeasurementOutcome {
        val record = records[id]
        return when {
            inPixels == null -> MeasurementOutcome.MeasurementTooLarge
            record == null -> MeasurementOutcome.UnknownComponent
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
