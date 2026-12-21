package dev.tonholo.ssrcompose.samples.server

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** Waits for each multiple of a period, counted from the first call. Multiples that passed by are dropped. */
internal class FixedRateWaiter(private val clock: TimeSource.WithComparableMarks) {
    private var nextDue: ComparableTimeMark? = null

    suspend fun await(period: Duration) {
        val due = nextDue ?: (clock.markNow() + period)
        delay(duration = -due.elapsedNow())
        val passed = (due.elapsedNow() / period).toInt()
        nextDue = due + period * (passed + 1)
    }
}
