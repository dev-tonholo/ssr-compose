package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

private val SHOWN_REPORT_INTERVAL = 50.milliseconds
private val REPORT_WINDOW = 1.seconds
private const val MAX_REPORTS_PER_WINDOW = 20

/** The measurements waiting to be sent, the latest of each component. They live on the main thread, with no locks. */
@MainThread
internal class ReportQueue(private val clock: TimeSource = TimeSource.Monotonic) {
    private var revision = 0L
    private val waiting = LinkedHashMap<Int, Measurement>()
    private val changed = Channel<Unit>(capacity = Channel.CONFLATED)
    private val sentReportTimes = ArrayDeque<TimeMark>()
    private var addedCount = 0L
    private val settledCount = MutableStateFlow(value = 0L)

    fun add(revision: Long, components: List<Measurement>) {
        if (revision != this.revision) dropWaiting()
        this.revision = revision
        components.forEach { measurement -> waiting[measurement.id] = measurement }
        addedCount++
        changed.trySend(element = Unit)
    }

    fun clear() {
        dropWaiting()
        changed.trySend(element = Unit)
    }

    /**
     * Waits until the reports waiting or being sent now are sent or dropped. Reports added later are not waited for,
     * so a component that keeps measuring cannot hold the caller back.
     */
    suspend fun awaitSent() {
        val addedBefore = addedCount
        settledCount.first { settled -> settled >= addedBefore }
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
                dropWaiting()
                continue
            }
            val remaining = paceRemaining(isPending = isPending(revision))
            when {
                remaining > Duration.ZERO -> withTimeoutOrNull(timeout = remaining) { changed.receive() }
                else -> sendNext(send = send)
            }
        }
    }

    private fun dropWaiting() {
        waiting.clear()
        settle(through = addedCount)
    }

    private suspend fun sendNext(send: suspend (ConsumerMessage.ComponentMeasured) -> Unit) {
        val message = take()
        val takenCount = addedCount
        try {
            send(message)
            sentReportTimes.addLast(element = clock.markNow())
        } finally {
            settle(through = takenCount)
        }
    }

    private fun settle(through: Long) {
        settledCount.update { settled -> maxOf(settled, through) }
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
