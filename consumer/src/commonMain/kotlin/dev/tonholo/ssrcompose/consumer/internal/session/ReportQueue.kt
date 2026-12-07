package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

private val SHOWN_REPORT_INTERVAL = 50.milliseconds
private val REPORT_WINDOW = 1.seconds
private const val MAX_REPORTS_PER_WINDOW = 20

/** The measurements waiting to be sent, the latest one of each component. Use it on the main thread. */
internal class ReportQueue(private val clock: TimeSource = TimeSource.Monotonic) {
    private var revision = 0L
    private val waiting = LinkedHashMap<Int, Measurement>()
    private val changed = Channel<Unit>(capacity = Channel.CONFLATED)
    private val sentReportTimes = ArrayDeque<TimeMark>()

    fun add(revision: Long, components: List<Measurement>) {
        if (revision != this.revision) waiting.clear()
        this.revision = revision
        components.forEach { measurement -> waiting[measurement.id] = measurement }
        changed.trySend(element = Unit)
    }

    fun clear() {
        waiting.clear()
        changed.trySend(element = Unit)
    }

    /** Sends pending reports under the rolling limit and spaces shown reports by 50 ms. */
    suspend fun sendPaced(
        isPending: (Long) -> Boolean,
        isCurrent: (Long) -> Boolean,
        send: suspend (ConsumerMessage.ComponentMeasured) -> Unit,
    ): Nothing {
        while (true) {
            while (waiting.isEmpty()) changed.receive()
            if (!isCurrent(revision)) {
                waiting.clear()
                continue
            }
            val remaining = paceRemaining(isPending = isPending(revision))
            when {
                remaining > Duration.ZERO -> withTimeoutOrNull(timeout = remaining) { changed.receive() }
                else -> {
                    send(take())
                    sentReportTimes.addLast(element = clock.markNow())
                }
            }
        }
    }

    private fun paceRemaining(isPending: Boolean): Duration {
        while (sentReportTimes.firstOrNull()?.hasExpired() == true) {
            sentReportTimes.removeFirst()
        }
        val oldest = sentReportTimes.firstOrNull()
        val latest = sentReportTimes.lastOrNull()
        val windowWait = when {
            oldest != null && sentReportTimes.size >= MAX_REPORTS_PER_WINDOW -> REPORT_WINDOW - oldest.elapsedNow()
            else -> Duration.ZERO
        }
        val shownWait = when {
            latest == null || isPending -> Duration.ZERO
            else -> SHOWN_REPORT_INTERVAL - latest.elapsedNow()
        }
        return maxOf(windowWait, shownWait)
    }

    private fun TimeMark.hasExpired() = elapsedNow() >= REPORT_WINDOW

    private fun take(): ConsumerMessage.ComponentMeasured {
        val message = ConsumerMessage.ComponentMeasured(revision = revision, components = waiting.values.toList())
        waiting.clear()
        return message
    }
}
