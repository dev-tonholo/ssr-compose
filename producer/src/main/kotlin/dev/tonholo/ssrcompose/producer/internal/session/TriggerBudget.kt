package dev.tonholo.ssrcompose.producer.internal.session

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val WINDOW = 1.seconds

/** Counts trigger and unreadable-frame reports within a session. */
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
}
