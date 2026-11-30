package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.Measurement

/** What a live screen is told, from any thread, and takes on its scene thread. */
internal sealed interface MeasuringEvent {
    /** The [components] the device measured in the document it holds at [revision]. */
    data class Reported(val revision: Long, val components: List<Measurement>) : MeasuringEvent

    /** The measuring context rose, so the screen has to be read again. */
    data object ContextChanged : MeasuringEvent
}
