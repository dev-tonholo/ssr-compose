package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withTimeoutOrNull

private val SPACED_REPORT_INTERVAL = 50.milliseconds
private val REPORT_WINDOW = 1.seconds
private const val MAX_REPORTS_PER_WINDOW = 20

/** Paces messages: at most 20 in a rolling second, and a spaced one at least 50 ms after the one before. */
@MainThread
internal class ReportPacer(private val clock: TimeSource) {
    private val sentTimes = ArrayDeque<TimeMark>()

    /** Runs [send] when a message may leave now. Else returns at the next change, or when one may leave. */
    suspend fun whenAllowed(isSpaced: Boolean, changed: ReceiveChannel<Unit>, send: suspend () -> Unit) {
        val remaining = remaining(isSpaced = isSpaced)
        if (remaining > Duration.ZERO) {
            withTimeoutOrNull(timeout = remaining) { changed.receive() }
            return
        }
        send()
        sent()
    }

    private fun remaining(isSpaced: Boolean): Duration {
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

    private fun sent() {
        sentTimes.addLast(element = clock.markNow())
    }

    private fun TimeMark.hasExpired() = elapsedNow() >= REPORT_WINDOW
}
