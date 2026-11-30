package dev.tonholo.ssrcompose.producer.internal.measuring

/** What a live screen had to ignore in the measurements it was given. Each call runs on the scene thread. */
internal interface MeasuringObserver {
    /**
     * A report named the latest revision and an id that is no component of it. Called once for such a report, however
     * many ids it names that way.
     */
    fun onUnknownComponent() = Unit
}
