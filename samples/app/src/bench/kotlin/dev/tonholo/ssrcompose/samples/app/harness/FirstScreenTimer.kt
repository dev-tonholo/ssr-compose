package dev.tonholo.ssrcompose.samples.app.harness

private const val NANOS_PER_MILLI = 1_000_000
private const val NOT_YET = -1L

/**
 * Times one run from the first time the app starts to connect to the end of the first frame that draws a document.
 * The report of that frame comes later than the draw. It is found by the time the frame started.
 */
internal class FirstScreenTimer(private val nanoTime: () -> Long = System::nanoTime) {
    @Volatile
    private var connectingNanos = NOT_YET

    @Volatile
    private var drawnFrameMillis = NOT_YET

    @Volatile
    private var frameEndNanos = NOT_YET

    fun onConnecting() {
        if (connectingNanos == NOT_YET) connectingNanos = nanoTime()
    }

    /** Takes a draw of the document in the frame that started at [frameMillis], as `View.getDrawingTime` tells. */
    fun onDrawn(frameMillis: Long) {
        if (drawnFrameMillis == NOT_YET) drawnFrameMillis = frameMillis
    }

    /** Takes the times of one frame, as `FrameMetrics` gives them. The frame ends at intended vsync plus total. */
    fun onFrame(vsyncNanos: Long, intendedVsyncNanos: Long, totalNanos: Long) {
        if (vsyncNanos / NANOS_PER_MILLI == drawnFrameMillis) frameEndNanos = intendedVsyncNanos + totalNanos
    }

    /** The time from the first connect to the end of the first document frame, or null when it is not known. */
    fun millis(): Double? {
        val start = connectingNanos
        val end = frameEndNanos
        if (start == NOT_YET || end == NOT_YET) return null
        return (end - start).toDouble() / NANOS_PER_MILLI
    }
}
