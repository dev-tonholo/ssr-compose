package dev.tonholo.ssrcompose.samples.app.harness

private const val NANOS_PER_MILLI = 1_000_000.0
private const val NOT_YET = -1L

/**
 * Times one run from the first time the app starts to connect to the end of the first frame that draws a document.
 * The frame reports come later than the draw, in the order of the frames.
 */
internal class FirstScreenTimer(private val nanoTime: () -> Long = System::nanoTime) {
    @Volatile
    private var connectingNanos = NOT_YET

    @Volatile
    private var drawnNanos = NOT_YET

    @Volatile
    private var frameEndNanos = NOT_YET

    private var isFrameDecided = false

    fun onConnecting() {
        if (connectingNanos == NOT_YET) connectingNanos = nanoTime()
    }

    fun onDrawn() {
        if (drawnNanos == NOT_YET) drawnNanos = nanoTime()
    }

    /**
     * Takes the report of one frame, on the clock of [nanoTime]. [dropped] is how many reports were lost just before
     * this one. When the frame of the first draw may be among them, there is no time.
     */
    fun onFrame(intendedVsyncNanos: Long, totalNanos: Long, dropped: Int) {
        val drawn = drawnNanos
        val end = intendedVsyncNanos + totalNanos
        if (isFrameDecided || drawn == NOT_YET || end < drawn) return
        isFrameDecided = true
        if (dropped == 0 && intendedVsyncNanos <= drawn) frameEndNanos = end
    }

    /** The time from the one to the other, or null when it is not known. */
    fun millis(): Double? {
        val start = connectingNanos
        val end = frameEndNanos
        if (start == NOT_YET || end == NOT_YET) return null
        return (end - start) / NANOS_PER_MILLI
    }
}
