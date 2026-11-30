package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize

/**
 * The device's latest reported [size] in pixels and slot constraints for one [ComponentHole].
 */
internal data class HoleMeasurement(
    val size: IntSize,
    val slots: Map<String, Constraints> = emptyMap(),
)

/**
 * Holds the latest [measurement] reported by the device, the incoming [constraints] of the hole's latest measure, and
 * whether a layout asked for its intrinsic size (`intrinsicsAsked` clears on a measure with no query since, tracked by
 * `askedSinceMeasure`).
 */
internal class ComponentHole {
    var measurement: HoleMeasurement? by mutableStateOf(value = null)
    var constraints: Constraints? = null
    var intrinsicsAsked: Boolean = false
    var askedSinceMeasure: Boolean = false
}
