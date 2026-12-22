package dev.tonholo.ssrcompose.producer.animation

import kotlin.time.Duration
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import kotlin.time.TimeSource.Monotonic.markNow

/** The frames one animating screen got in a window, and the longest time it went without one. */
internal data class ScreenFrames(val count: Int, val longestGap: Duration)

/** The frames of one animating screen. Use it on the scene thread only. */
internal class ScreenLog {
    private var count = 0
    private var longestGap = Duration.ZERO
    private var latest: ValueTimeMark? = null

    fun rendered(at: ValueTimeMark = markNow()) {
        val previous = latest ?: return
        longestGap = maxOf(longestGap, at - previous)
        latest = at
        count++
    }

    fun start(at: ValueTimeMark) {
        count = 0
        longestGap = Duration.ZERO
        latest = at
    }

    fun stop(at: ValueTimeMark): ScreenFrames {
        val previous = checkNotNull(value = latest) { "The log was not started" }
        latest = null
        return ScreenFrames(count = count, longestGap = maxOf(longestGap, at - previous))
    }
}

/** The logs of the animating screens of one case. Use it on the scene thread only. */
internal class FrameLog {
    private val screens = mutableListOf<ScreenLog>()

    fun join(): ScreenLog = ScreenLog().also { screens += it }

    fun start(at: ValueTimeMark) = screens.forEach { it.start(at = at) }

    fun stop(at: ValueTimeMark): List<ScreenFrames> = screens.map { it.stop(at = at) }
}
