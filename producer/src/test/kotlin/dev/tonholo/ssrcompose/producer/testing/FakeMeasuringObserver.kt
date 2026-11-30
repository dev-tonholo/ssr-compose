package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver

/** Counts what a live screen reports about the measurements it is given. */
internal class FakeMeasuringObserver : MeasuringObserver {
    var unknownComponents: Int = 0
        private set

    var measurementsTooLarge: Int = 0
        private set

    var layoutNotSettled: Int = 0
        private set

    override fun onUnknownComponent() {
        unknownComponents++
    }

    override fun onMeasurementTooLarge() {
        measurementsTooLarge++
    }

    override fun onLayoutNotSettled() {
        layoutNotSettled++
    }
}
