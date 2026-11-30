package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density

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
        var namesUnknownComponent = false
        val reached = Snapshot.withMutableSnapshot {
            report.components.map { measurement ->
                val record = records[measurement.id]
                if (record == null) namesUnknownComponent = true
                record?.report(
                    revision = report.revision,
                    measurement = measurement.toHoleMeasurement(density = density),
                ) == true
            }
        }
        if (namesUnknownComponent && report.revision == records.latestRevision) observer.onUnknownComponent()
        return reached.any { it }
    }
}
