package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement

/** Recognizes shown components whose measurements drift from their acknowledged report. */
internal class StateLedComponents(private val onChanged: (id: Int, stateLed: Boolean) -> Unit) {
    private val lastSent = HashMap<Int, SentMeasurement>()
    private val led = HashSet<Int>()

    fun sent(measurement: Measurement, generation: Long) {
        lastSent[measurement.id] = SentMeasurement(measurement = measurement, generation = generation)
    }

    fun refreshBaseline(measurement: Measurement, generation: Long) {
        val sent = lastSent[measurement.id] ?: return
        if (sent.generation != generation && sent.measurement == measurement) {
            lastSent[measurement.id] = sent.copy(generation = generation)
        }
    }

    fun observe(node: DocumentNode.Component, generation: Long, measure: () -> Measurement?) {
        val sent = lastSent[node.id]?.takeIf { node.measured && it.generation == generation && node.id !in led }
            ?.measurement?.takeIf { it.matches(node = node) } ?: return
        val actual = measure() ?: return
        if (sent != actual) {
            led.add(element = node.id)
            onChanged(node.id, true)
        }
    }

    fun forget(leftIds: Set<Int>) {
        for (id in leftIds) {
            lastSent.remove(key = id)
            if (led.remove(element = id)) onChanged(id, false)
        }
    }

    fun clear() {
        lastSent.clear()
        val removed = led.toList()
        led.clear()
        removed.forEach { id -> onChanged(id, false) }
    }

    private data class SentMeasurement(val measurement: Measurement, val generation: Long)
}

private fun Measurement.matches(node: DocumentNode.Component): Boolean =
    width == node.width && height == node.height && hasMatchingSlotSpaces(node = node)

private fun Measurement.hasMatchingSlotSpaces(node: DocumentNode.Component): Boolean {
    var expectedCount = 0
    for ((name, slot) in node.slots) {
        val space = slot.space ?: continue
        expectedCount++
        if (slots[name] != space) return false
    }
    return expectedCount == slots.size
}
