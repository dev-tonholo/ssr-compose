package dev.tonholo.ssrcompose.samples.app.harness

/** The frames of one phase. [statistics] is null when their times were not kept. */
internal data class FrameFigures(val count: Int, val statistics: FrameStatistics?)

/** Counts the frames of one phase and, when [keepsEach], keeps the timing of each. Not safe for concurrent use. */
internal class FrameLog(private val keepsEach: Boolean) {
    private val kept = ArrayList<FrameTiming>()
    private var count = 0

    var droppedReports = 0
        private set

    val keptCount: Int get() = kept.size

    fun add(timing: FrameTiming, dropped: Int) {
        count++
        droppedReports += dropped
        if (keepsEach) kept += timing
    }

    fun figures() = FrameFigures(
        count = count,
        statistics = if (keepsEach) frameStatistics(frames = kept) else null,
    )

    fun clear() {
        kept.clear()
        count = 0
        droppedReports = 0
    }
}
