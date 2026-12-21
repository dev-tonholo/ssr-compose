package dev.tonholo.ssrcompose.samples.server

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** Waits for each multiple of a period, counted from the first call. Multiples that passed by are dropped. */
internal class FixedRateWaiter(private val clock: TimeSource.WithComparableMarks) {
    private var nextDue: ComparableTimeMark? = null

    suspend fun await(period: Duration) {
        val due = upcoming(multiple = nextDue ?: (clock.markNow() + period), period = period)
        delay(duration = -due.elapsedNow())
        nextDue = due + period
    }

    private fun upcoming(multiple: ComparableTimeMark, period: Duration): ComparableTimeMark {
        val late = multiple.elapsedNow()
        if (late < Duration.ZERO) return multiple
        return multiple + period * ((late / period).toInt() + 1)
    }
}
