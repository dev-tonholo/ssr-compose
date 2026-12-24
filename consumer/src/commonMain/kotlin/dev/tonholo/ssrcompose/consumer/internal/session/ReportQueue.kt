package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The measurements waiting to be sent, the latest one of each component, and the acknowledgement of the latest handled
 * frame. After [confirmWaiting], the measurements added later form a second group. A new [viewport] is sent here too,
 * since it shares their limit, and dropping the reports leaves it waiting. The answer to the latest refused patch goes
 * out first, outside the limit, and only [clear] drops it. They live on the main thread, with no locks.
 * Only the wait for an acknowledgement to leave may end elsewhere, where it does no more than [QueueProgress.settle].
 */
@MainThread
internal class ReportQueue(clock: TimeSource = TimeSource.Monotonic) {
    /** The revision the waiting measurements belong to. A new one drops them. */
    private var revision = 0L
        set(value) {
            if (value != field) dropWaiting()
            field = value
        }
    private val waiting = WaitingMeasurements()
    private val changed = Channel<Unit>(capacity = Channel.CONFLATED)
    private val pacer = ReportPacer(clock = clock)
    private val progress = QueueProgress()
    private var acknowledgement: QueuedAcknowledgement? = null
    val viewport = ViewportReports(onDue = { changed.trySend(element = Unit) })
    val refusal = PatchRefusal(onDue = { changed.trySend(element = Unit) })

    /** A viewport waits for the acknowledgement queued now, and for the one of a confirmed document. */
    private val isViewportNext: Boolean
        get() = viewport.isDue && acknowledgement == null && waiting.confirmedThrough == null

    private val isAnythingDue: Boolean
        get() = refusal.isDue || waiting.hasNext || acknowledgement != null || isViewportNext

    fun add(revision: Long, components: List<Measurement>) {
        this.revision = revision
        waiting.put(components = components)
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
            settlesAheadOfLater = waiting.confirmedThrough?.takeIf { waiting.hasLater },
        )
        changed.trySend(element = Unit)
    }

    /**
     * Makes the measurements of [revision] waiting now go out as they are, before the next acknowledgement, and returns
     * them. Measurements added from now on go out after it, also when nothing waits now.
     */
    fun confirmWaiting(revision: Long): List<Measurement> {
        this.revision = revision
        return waiting.confirm(through = progress.queued)
    }

    /** Drops the waiting reports, the acknowledgement and the refusal, and ends every wait for them. */
    fun clear() {
        acknowledgement = null
        refusal.drop()
        clearKeepingAcknowledgement()
    }

    /**
     * Drops the waiting reports and ends every wait for them. When the acknowledgement waits behind them, they are
     * kept, and go out before it. Measurements added after [confirmWaiting] are dropped in both cases.
     */
    fun clearKeepingAcknowledgement() {
        when {
            waiting.confirmedThrough != null && acknowledgement != null -> waiting.dropLater()
            !isAcknowledgementHeld() -> dropWaiting()
        }
        changed.trySend(element = Unit)
    }

    /**
     * Waits until the reports waiting or being sent now, and the acknowledgement, are sent or dropped.
     * Reports added later are not waited for.
     */
    suspend fun awaitSent() = progress.awaitSettled()

    /**
     * Sends reports under the rolling limit, shown ones 50 ms apart unless an acknowledgement waits behind them.
     * The acknowledgement goes out after the waiting reports, outside the limit. A due viewport goes before the
     * reports, under the same limit and with no spacing.
     * An acknowledgement is handed to [send] on the caller's thread, and its wait to leave goes on in [waitingContext].
     * Nothing else is chosen until it left.
     */
    suspend fun sendPaced(
        isPending: (Long) -> Boolean,
        isCurrent: (Long) -> Boolean,
        waitingContext: CoroutineContext = EmptyCoroutineContext,
        send: suspend (ConsumerMessage) -> Unit,
    ): Nothing = coroutineScope {
        var leaving: Job? = null
        while (isActive) {
            while (!isAnythingDue) changed.receive()
            val unsent = leaving?.takeIf { job -> job.isActive }
            when {
                unsent != null -> unsent.join()
                refusal.isDue -> send(refusal.take())
                acknowledgement != null && !isAcknowledgementHeld() ->
                    leaving = sendAcknowledgement(waitingContext = waitingContext, send = send)
                acknowledgement == null && waiting.hasNext && !isCurrent(revision) -> dropWaiting()
                isViewportNext -> pacer.whenAllowed(isSpaced = false, changed = changed) { send(viewport.take()) }
                else -> sendReport(isPending = isPending(revision), send = send)
            }
        }
        awaitCancellation()
    }

    private suspend fun sendReport(isPending: Boolean, send: suspend (ConsumerMessage) -> Unit) =
        pacer.whenAllowed(isSpaced = !isPending && acknowledgement == null, changed = changed) {
            val settledNumber = waiting.confirmedThrough
                ?: acknowledgement?.let { queued -> queued.sequence - 1 }
                ?: progress.queued
            val report = ConsumerMessage.ComponentMeasured(revision = revision, components = waiting.take())
            progress.settlingAfter(number = settledNumber) { send(report) }
        }

    private fun isAcknowledgementHeld(): Boolean {
        val queued = acknowledgement ?: return false
        return waiting.hasNext && progress.settledThrough < queued.sequence - 1
    }

    private fun CoroutineScope.sendAcknowledgement(
        waitingContext: CoroutineContext,
        send: suspend (ConsumerMessage) -> Unit,
    ): Job {
        val queued = checkNotNull(acknowledgement)
        acknowledgement = null
        waiting.release()
        val settledNumber = when {
            waiting.hasLater -> queued.settlesAheadOfLater ?: queued.sequence
            else -> progress.queued
        }
        return launch(context = waitingContext, start = CoroutineStart.UNDISPATCHED) {
            progress.settlingAfter(number = settledNumber) { send(queued.message) }
        }
    }

    private fun dropWaiting() {
        waiting.clear()
        progress.settle(number = progress.queued)
    }
}

/**
 * The latest measurement of each component. A confirmed group goes first, as it was, and holds back the later ones
 * until it is released.
 */
private class WaitingMeasurements {
    private val later = LinkedHashMap<Int, Measurement>()
    private var confirmed = emptyList<Measurement>()

    /** The queue number the confirmed group goes up to, or null when there is no group. It stays after it was taken. */
    var confirmedThrough: Long? = null
        private set

    val hasLater: Boolean get() = later.isNotEmpty()

    /** Whether there are measurements that may leave now. */
    val hasNext: Boolean get() = if (confirmedThrough == null) hasLater else confirmed.isNotEmpty()

    fun put(components: List<Measurement>) {
        components.forEach { measurement -> later[measurement.id] = measurement }
    }

    /** Starts the confirmed group with what waits now, and returns it. */
    fun confirm(through: Long): List<Measurement> {
        confirmed = later.values.toList()
        confirmedThrough = through
        later.clear()
        return confirmed
    }

    /** The measurements that leave next. Ask [hasNext] first. */
    fun take(): List<Measurement> {
        if (confirmedThrough == null) return later.values.toList().also { later.clear() }
        return confirmed.also { confirmed = emptyList() }
    }

    fun release() {
        confirmed = emptyList()
        confirmedThrough = null
    }

    fun dropLater() {
        later.clear()
    }

    fun clear() {
        dropLater()
        release()
    }
}

private class QueuedAcknowledgement(
    val message: ConsumerMessage.ScreenApplied,
    val sequence: Long,
    val settlesAheadOfLater: Long?,
)
