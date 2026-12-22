package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val SPACED_REPORT_INTERVAL = 50.milliseconds
private val REPORT_WINDOW = 1.seconds
private const val MAX_REPORTS_PER_WINDOW = 20

/** Tells how long a report must wait: at most 20 in a rolling second, and spaced reports 50 ms apart. */
@MainThread
internal class ReportPacer(private val clock: TimeSource) {
    private val sentTimes = ArrayDeque<TimeMark>()

    fun remaining(isSpaced: Boolean): Duration {
        while (sentTimes.firstOrNull()?.hasExpired() == true) {
            sentTimes.removeFirst()
        }
        val oldest = sentTimes.firstOrNull()
        val latest = sentTimes.lastOrNull()
        val windowWait = when {
            oldest != null && sentTimes.size >= MAX_REPORTS_PER_WINDOW -> REPORT_WINDOW - oldest.elapsedNow()
            else -> Duration.ZERO
        }
        val spacedWait = when {
            latest == null || !isSpaced -> Duration.ZERO
            else -> SPACED_REPORT_INTERVAL - latest.elapsedNow()
        }
        return maxOf(windowWait, spacedWait)
    }

    fun sent() {
        sentTimes.addLast(element = clock.markNow())
    }

    private fun TimeMark.hasExpired() = elapsedNow() >= REPORT_WINDOW
}
