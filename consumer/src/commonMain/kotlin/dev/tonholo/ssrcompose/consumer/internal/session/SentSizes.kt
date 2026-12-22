package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.consumer.internal.measure.StateLedMeasurementState
import dev.tonholo.ssrcompose.core.document.Measurement

/** Tells [stateLed] which sizes the producer has, each with the generation it was queued in. */
@MainThread
internal class SentSizes(private val stateLed: StateLedMeasurementState) {
    private val queuedGenerations = HashMap<Int, Long>()
    private val confirmedIds = HashSet<Int>()

    fun queue(components: List<Measurement>) {
        val generation = stateLed.generation()
        components.forEach { measurement -> queuedGenerations[measurement.id] = generation }
    }

    /** The sizes that confirm a shown document count as sent from the show on, before their report leaves. */
    fun confirm(components: List<Measurement>) {
        for (measurement in components) {
            markSent(measurement = measurement)
            confirmedIds.add(element = measurement.id)
        }
    }

    fun send(components: List<Measurement>) {
        for (measurement in components) {
            if (!confirmedIds.remove(element = measurement.id)) markSent(measurement = measurement)
        }
    }

    fun clear() {
        queuedGenerations.clear()
        confirmedIds.clear()
    }

    private fun markSent(measurement: Measurement) {
        val generation = queuedGenerations.remove(key = measurement.id) ?: return
        stateLed.components.sent(measurement = measurement, generation = generation)
    }
}
