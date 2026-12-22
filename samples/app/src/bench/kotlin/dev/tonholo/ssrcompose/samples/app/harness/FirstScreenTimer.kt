package dev.tonholo.ssrcompose.samples.app.harness

private const val NANOS_PER_MILLI = 1_000_000.0
private const val NOT_YET = -1L

/** Times one run from the first time the app starts to connect to the first time a document is drawn. */
internal class FirstScreenTimer(private val nanoTime: () -> Long = System::nanoTime) {
    @Volatile
    private var connectingNanos = NOT_YET

    @Volatile
    private var drawnNanos = NOT_YET

    fun onConnecting() {
        if (connectingNanos == NOT_YET) connectingNanos = nanoTime()
    }

    fun onDrawn() {
        if (drawnNanos == NOT_YET) drawnNanos = nanoTime()
    }

    /** The time between the two, or null when one of them has not happened. */
    fun millis(): Double? {
        val start = connectingNanos
        val end = drawnNanos
        if (start == NOT_YET || end == NOT_YET) return null
        return (end - start) / NANOS_PER_MILLI
    }
}
