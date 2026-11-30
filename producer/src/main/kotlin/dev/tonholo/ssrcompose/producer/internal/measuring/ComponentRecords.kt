package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput
import dev.tonholo.ssrcompose.producer.internal.reader.ReadComponent

/**
 * One record per component the latest document of one hosted screen shows. A component in a slot with no space is
 * not in the document, so it has none. Not safe for concurrent use.
 */
internal class ComponentRecords {
    private var records = emptyMap<Int, ComponentRecord>()

    /** Whether a component the document shows has no report for what it shows now. */
    val pending: Boolean get() = records.values.any { record -> !record.isMeasured }

    /** Whether the component [id], showing [input], has a report for it. */
    fun isMeasured(id: Int, input: ComponentInput): Boolean =
        records[id]?.let { record -> record.input == input && record.isMeasured } == true

    /** Takes the [components] of the latest read. */
    fun show(components: List<ReadComponent>) {
        records = components
            .filterNot { component -> component.inUnspacedSlot }
            .associate { component -> component.id to recordOf(component = component) }
    }

    /** Says that the frame numbered [revision] shows the latest read. */
    fun numbered(revision: Long) {
        records.values.forEach { record -> record.numbered(revision = revision) }
    }

    /**
     * Lays out each component [reports] measured with its new size and slot spaces, at [density].
     *
     * @return false when every report is applied to no component, so the screen need not be read again.
     */
    fun apply(reports: List<MeasurementReport>, density: Density): Boolean =
        reports.map { report -> applyReport(report = report, density = density) }.any { reached -> reached }

    private fun applyReport(report: MeasurementReport, density: Density): Boolean =
        Snapshot.withMutableSnapshot {
            report.components.map { measurement ->
                applyOne(measurement = measurement, revision = report.revision, density = density)
            }
        }.any { reached -> reached }

    private fun applyOne(measurement: Measurement, revision: Long, density: Density): Boolean {
        val inPixels = measurement.toHoleMeasurement(density = density)
        return records[measurement.id]?.report(revision = revision, measurement = inPixels) == true
    }

    private fun recordOf(component: ReadComponent): ComponentRecord =
        records[component.id]?.takeIf { record -> record.input == component.input }
            ?: ComponentRecord(input = component.input, hole = component.hole)
}
