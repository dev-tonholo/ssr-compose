package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput

/**
 * What a screen holds about one component its document shows, for as long as its [input] stays the same. A report
 * is valid for it from the revision in which the input first appeared, while the measuring context stays that of the
 * input.
 */
internal class ComponentRecord(val input: ComponentInput, private val hole: ComponentHole) {
    private var inputSince: Long? = null
    private var confirmedMeasurement: Measurement? = null

    /** Whether a report was accepted for the input. */
    var isMeasured: Boolean = false
        private set

    /** Whether the component can be laid out with a report, for its input or for an earlier one. */
    val hasUsableReport: Boolean get() = isMeasured || hole.usedMeasurement

    /** Whether a numbered frame shows the input. */
    val isNumbered: Boolean get() = inputSince != null

    /** Says that a frame numbered [revision] shows the input, if no earlier frame did. */
    fun numbered(revision: Long) {
        if (inputSince == null) inputSince = revision
    }

    /**
     * Lays the component out with [measurement], unless the input appeared after [revision] or [measuringContext] has
     * risen past the input's. A space for a slot the component does not give is not kept.
     * An equal report is cached when the scene next renders, so it does not invalidate this layout.
     */
    fun report(
        revision: Long,
        measuringContext: Long,
        measurement: Measurement,
        matchesFrame: Boolean = false,
    ): MeasurementOutcome {
        if (input.measuringContext != measuringContext || isStale(revision = revision)) return MeasurementOutcome.Stale
        val filtered = measurement.copy(slots = measurement.slots.filterKeys { name -> name in input.slots })
        isMeasured = true
        return when {
            matchesFrame -> {
                confirmedMeasurement = filtered
                MeasurementOutcome.Confirmed
            }
            else -> {
                confirmedMeasurement = null
                hole.measurement = filtered
                MeasurementOutcome.Applied
            }
        }
    }

    fun cacheConfirmedMeasurement() {
        confirmedMeasurement?.let { measurement -> hole.measurement = measurement }
        confirmedMeasurement = null
    }

    private fun isStale(revision: Long): Boolean = inputSince?.let { since -> revision < since } != false
}
