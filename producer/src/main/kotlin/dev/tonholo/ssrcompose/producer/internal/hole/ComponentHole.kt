package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.Measurement

/**
 * A reported [size] in pixels and slot constraints for one [ComponentHole], at one density.
 */
internal data class HoleMeasurement(
    val size: IntSize,
    val slots: Map<String, Constraints> = emptyMap(),
)

/**
 * Holds the latest [measurement] reported by the device, in dp, the incoming [constraints] of the hole's latest
 * measure, and whether a layout asked for its intrinsic size. A marked hole stays [intrinsicsAsked] through a render
 * unless, after a [requestMeasure], the hole was measured in the main pass and no query reached it.
 */
internal class ComponentHole {
    var measurement: Measurement? by mutableStateOf(value = null)
    var constraints: Constraints? = null

    /** Whether the latest measure laid the hole out with its [measurement]. It cannot when that is too large. */
    var usedMeasurement: Boolean = false
    private var asked: Boolean = false
    private var askedSinceRequest: Boolean = false
    private var measuredSinceRequest: Boolean = false
    private var measureRequests: Int by mutableIntStateOf(value = 0)

    val intrinsicsAsked: Boolean
        get() = asked && (askedSinceRequest || !measuredSinceRequest)

    /** Marks the hole as asked, and observes the request counter so that a [requestMeasure] runs the asker again. */
    fun recordIntrinsicQuery() {
        observeMeasureRequests()
        asked = true
        askedSinceRequest = true
    }

    /** Observes the request counter in both passes, and counts only a main pass measure toward clearing the mark. */
    fun recordMeasure(isLookingAhead: Boolean) {
        observeMeasureRequests()
        if (!isLookingAhead) measuredSinceRequest = true
    }

    /** Asks Compose to measure the hole again and to run again every layout that asked it for its intrinsic size. */
    fun requestMeasure() {
        asked = intrinsicsAsked
        askedSinceRequest = false
        measuredSinceRequest = false
        measureRequests++
    }

    private fun observeMeasureRequests(): Int = measureRequests
}
