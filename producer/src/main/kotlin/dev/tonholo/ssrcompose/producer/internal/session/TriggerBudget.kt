package dev.tonholo.ssrcompose.producer.internal.session

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val WINDOW = 1.seconds

/** Counts what a session acts on in each second: triggers, refusal reports and font changes. */
internal class TriggerBudget(private val perSecond: Int, private val timeSource: TimeSource) {
    private var windowStart: TimeMark? = null
    private var taken = 0

    fun tryTake(): Boolean {
        val start = windowStart
        if (start == null || start.elapsedNow() >= WINDOW) {
            windowStart = timeSource.markNow()
            taken = 0
        }
        if (taken >= perSecond) return false
        taken++
        return true
    }

    /** The time until the next window starts, or zero when a unit is free. */
    fun untilNextWindow(): Duration {
        val start = windowStart
        if (start == null || taken < perSecond) return Duration.ZERO
        return (WINDOW - start.elapsedNow()).coerceAtLeast(minimumValue = Duration.ZERO)
    }
}
