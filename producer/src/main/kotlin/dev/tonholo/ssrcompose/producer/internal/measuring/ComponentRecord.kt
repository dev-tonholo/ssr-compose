package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHole
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import dev.tonholo.ssrcompose.producer.internal.reader.ComponentInput

/**
 * What a screen holds about one component its document shows, for as long as its [input] stays the same. A report
 * is valid for it from the revision in which the input first appeared.
 */
internal class ComponentRecord(val input: ComponentInput, private val hole: ComponentHole) {
    private var inputSince: Long? = null

    /** Whether a report was applied for the input. */
    var isMeasured: Boolean = false
        private set

    /** Says that a frame numbered [revision] shows the input, if no earlier frame did. */
    fun numbered(revision: Long) {
        if (inputSince == null) inputSince = revision
    }

    /**
     * Lays the component out with [measurement], unless the input appeared after [revision]. A space for a slot the
     * component does not give is not kept.
     *
     * @return whether the measurement was applied.
     */
    fun report(revision: Long, measurement: HoleMeasurement): Boolean {
        if (isStale(revision = revision)) return false
        hole.measurement = measurement.copy(slots = measurement.slots.filterKeys { name -> name in input.slots })
        isMeasured = true
        return true
    }

    private fun isStale(revision: Long): Boolean = inputSince?.let { since -> revision < since } != false
}
