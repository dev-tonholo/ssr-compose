package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.internal.document.allChildren
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument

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

    fun retain(document: ScreenDocument?) {
        if (lastSent.isEmpty() && led.isEmpty()) return
        val present = document?.root?.depthFirst { it.allChildren }?.filterIsInstance<DocumentNode.Component>()
            ?.mapTo(mutableSetOf()) { it.id }.orEmpty()
        lastSent.keys.retainAll(elements = present)
        val removed = led - present
        led.removeAll(elements = removed)
        removed.forEach { id -> onChanged(id, false) }
    }

    private data class SentMeasurement(val measurement: Measurement, val generation: Long)
}

private fun Measurement.matches(node: DocumentNode.Component) =
    width == node.width && height == node.height && slots == node.slots.mapNotNull { (name, slot) ->
        slot.space?.let { name to it }
    }.toMap()
