package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement

/**
 * Applies measurement reports to the components of one hosted screen's [records], and tells [observer] what it had to
 * ignore. Not safe for concurrent use.
 */
internal class ReportApplier(private val records: ComponentRecords, private val observer: MeasuringObserver) {
    /**
     * Lays out each component [reports] measured with its new size and slot spaces, at [density].
     *
     * @return false when every report is applied to no component, so the screen need not be read again.
     */
    fun apply(reports: List<MeasurementReport>, density: Density): Boolean =
        reports.map { report -> applyReport(report = report, density = density) }.any { reached -> reached }

    private fun applyReport(report: MeasurementReport, density: Density): Boolean {
        val outcomes = Snapshot.withMutableSnapshot {
            report.components.mapTo(destination = HashSet()) { measurement ->
                val inPixels = measurement.toHoleMeasurementOrNull(density = density)
                applyOne(id = measurement.id, inPixels = inPixels, revision = report.revision)
            }
        }
        if (MeasurementOutcome.MeasurementTooLarge in outcomes) observer.onMeasurementTooLarge()
        if (MeasurementOutcome.UnknownComponent in outcomes && report.revision == records.latestRevision) {
            observer.onUnknownComponent()
        }
        return MeasurementOutcome.Applied in outcomes
    }

    private fun applyOne(id: Int, inPixels: HoleMeasurement?, revision: Long): MeasurementOutcome {
        val record = records[id]
        return when {
            inPixels == null -> MeasurementOutcome.MeasurementTooLarge
            record == null -> MeasurementOutcome.UnknownComponent
            else -> {
                val applied = record.report(revision = revision, measurement = inPixels)
                if (applied) MeasurementOutcome.Applied else MeasurementOutcome.Stale
            }
        }
    }
}
