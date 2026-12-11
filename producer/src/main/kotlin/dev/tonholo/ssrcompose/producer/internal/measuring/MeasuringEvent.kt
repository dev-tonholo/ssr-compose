package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.Measurement

/** What a live screen is told, from any thread, and takes on its scene thread. */
internal sealed interface MeasuringEvent {
    /**
     * The [components] the device measured in the document it holds at [revision], plus [extraCallsById] for
     * same-revision calls folded into each surviving component and [revisionsById] when overflow merging combines
     * measurements from multiple revisions.
     */
    data class Reported(
        val revision: Long,
        val components: List<Measurement>,
        val extraCallsById: Map<Int, Int> = emptyMap(),
        val revisionsById: Map<Int, Long> = emptyMap(),
    ) : MeasuringEvent

    /** Distinct [revisions] from reports folded away during queue compaction, in ascending order. */
    data class FoldedRevisions(val revisions: List<Long>) : MeasuringEvent

    /** The device is done with the frame at [revision]. [shown] is whether it showed that frame. */
    data class Applied(val revision: Long, val shown: Boolean) : MeasuringEvent

    /** The measuring context rose, so the screen has to be read again. */
    data object ContextChanged : MeasuringEvent
}
