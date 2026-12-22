package dev.tonholo.ssrcompose.producer.animation

import kotlin.time.Duration
import kotlin.time.TimeSource.Monotonic.ValueTimeMark
import kotlin.time.TimeSource.Monotonic.markNow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

/** The frames one animating screen got in a window, and the longest time it went without one. */
internal data class ScreenFrames(val count: Int, val longestGap: Duration)

/** The frames of one animating screen. The scene thread writes it. */
internal class ScreenLog {
    @Volatile
    private var count = 0

    @Volatile
    private var longestGap = Duration.ZERO

    @Volatile
    private var latest: ValueTimeMark? = null

    @Volatile
    private var from: ValueTimeMark? = null

    fun rendered() {
        val start = from ?: return
        val now = markNow()
        longestGap = maxOf(longestGap, now - (latest ?: start))
        latest = now
        count++
    }

    fun start(at: ValueTimeMark) {
        count = 0
        longestGap = Duration.ZERO
        latest = null
        from = at
    }

    fun stop(): ScreenFrames {
        val start = checkNotNull(from)
        from = null
        return ScreenFrames(count = count, longestGap = maxOf(longestGap, (latest ?: start).elapsedNow()))
    }
}

/** The logs of the animating screens of one case. */
internal class FrameLog {
    private val screens = MutableStateFlow<List<ScreenLog>>(emptyList())

    fun join(): ScreenLog = screens.updateAndGet { it + ScreenLog() }.last()

    fun start(at: ValueTimeMark) = screens.value.forEach { it.start(at = at) }

    fun stop(): List<ScreenFrames> = screens.value.map { it.stop() }
}
