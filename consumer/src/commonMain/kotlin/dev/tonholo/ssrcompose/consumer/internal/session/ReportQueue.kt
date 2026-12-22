package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The measurements waiting to be sent, the latest one of each component, and the acknowledgement of the latest handled
 * frame. They live on the main thread, with no locks.
 */
@MainThread
internal class ReportQueue(clock: TimeSource = TimeSource.Monotonic) {
    private var revision = 0L
    private val waiting = LinkedHashMap<Int, Measurement>()
    private val changed = Channel<Unit>(capacity = Channel.CONFLATED)
    private val pacer = ReportPacer(clock = clock)
    private val progress = QueueProgress()
    private var acknowledgement: QueuedAcknowledgement? = null

    fun add(revision: Long, components: List<Measurement>) {
        if (revision != this.revision) dropWaiting()
        this.revision = revision
        components.forEach { measurement -> waiting[measurement.id] = measurement }
        progress.enqueue()
        changed.trySend(element = Unit)
    }

    /**
     * Keeps only the latest acknowledgement. It follows the measurements waiting now, which go out first, and is not
     * paced. Measurements added after it do not hold it back.
     */
    fun acknowledge(revision: Long, shown: Boolean) {
        acknowledgement = QueuedAcknowledgement(
            message = ConsumerMessage.ScreenApplied(revision = revision, shown = shown),
            sequence = progress.enqueue(),
        )
        changed.trySend(element = Unit)
    }

    /** Drops the waiting reports and the acknowledgement, and ends every wait for them. */
    fun clear() {
        acknowledgement = null
        clearKeepingAcknowledgement()
    }

    /** Drops the waiting reports and ends every wait for them. The acknowledgement still goes out. */
    fun clearKeepingAcknowledgement() {
        dropWaiting()
        changed.trySend(element = Unit)
    }

    /** Current queue sequence number, used to check whether anything added after it failed or was dropped. */
    val position: Long get() = progress.queued

    /**
     * Waits until the reports waiting or being sent now, and the acknowledgement, are sent or dropped, and returns
     * whether every waited item after [since] was sent. Reports added later are not waited for.
     */
    suspend fun awaitSent(since: Long? = null): Boolean =
        if (since != null) progress.awaitSettled(since = since) else progress.awaitSettled()

    /**
     * Sends reports under the rolling limit, shown ones 50 ms apart unless an acknowledgement waits behind them.
     * The acknowledgement goes out after the waiting reports, outside the limit.
     */
    suspend fun sendPaced(
        isPending: (Long) -> Boolean,
        isCurrent: (Long) -> Boolean,
        send: suspend (ConsumerMessage) -> Unit,
    ): Nothing {
        while (true) {
            while (waiting.isEmpty() && acknowledgement == null) changed.receive()
            when {
                isAcknowledgementDue() -> sendAcknowledgement(send = send)
                !isCurrent(revision) -> dropWaiting()
                else -> sendReport(isPending = isPending(revision), send = send)
            }
        }
    }

    private suspend fun sendReport(isPending: Boolean, send: suspend (ConsumerMessage) -> Unit) {
        val remaining = pacer.remaining(isSpaced = !isPending && acknowledgement == null)
        when {
            remaining > Duration.ZERO -> withTimeoutOrNull(timeout = remaining) { changed.receive() }
            else -> {
                val settledNumber = acknowledgement?.let { queued -> queued.sequence - 1 } ?: progress.queued
                progress.settlingAfter(number = settledNumber) { send(takeReport()) }
                pacer.sent()
            }
        }
    }

    private fun isAcknowledgementDue(): Boolean {
        val queued = acknowledgement ?: return false
        return waiting.isEmpty() || progress.settledThrough >= queued.sequence - 1
    }

    private suspend fun sendAcknowledgement(send: suspend (ConsumerMessage) -> Unit) {
        val queued = checkNotNull(acknowledgement)
        acknowledgement = null
        val settledNumber = if (waiting.isEmpty()) progress.queued else queued.sequence
        progress.settlingAfter(number = settledNumber) { send(queued.message) }
    }

    private fun dropWaiting() {
        waiting.clear()
        progress.drop(number = progress.queued)
    }

    private fun takeReport(): ConsumerMessage.ComponentMeasured {
        val message = ConsumerMessage.ComponentMeasured(revision = revision, components = waiting.values.toList())
        waiting.clear()
        return message
    }
}

private class QueuedAcknowledgement(val message: ConsumerMessage.ScreenApplied, val sequence: Long)
