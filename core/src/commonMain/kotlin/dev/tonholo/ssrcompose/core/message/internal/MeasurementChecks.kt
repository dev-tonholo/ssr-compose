package dev.tonholo.ssrcompose.core.message.internal

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.MAX_MEASUREMENTS
import dev.tonholo.ssrcompose.core.message.MAX_SLOT_SPACES

internal fun requireMeasurements(components: List<Measurement>) {
    require(components.size <= MAX_MEASUREMENTS) {
        "A ComponentMeasured holds at most $MAX_MEASUREMENTS measurements, was ${components.size}"
    }
    val slotSpaces = components.sumOf { measurement -> measurement.slots.size }
    require(slotSpaces <= MAX_SLOT_SPACES) {
        "A ComponentMeasured holds at most $MAX_SLOT_SPACES slot spaces, was $slotSpaces"
    }
    val ids = HashSet<Int>()
    components.forEach { measurement ->
        require(ids.add(measurement.id)) { "The component ${measurement.id} is measured twice" }
    }
}
