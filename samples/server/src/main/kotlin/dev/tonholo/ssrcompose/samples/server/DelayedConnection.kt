package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val WAITING_FRAMES_PER_DIRECTION = 1_024

/** [connection] as seen over a network that is [delay] late in each direction. No delay gives [connection] back. */
internal fun CoroutineScope.delayedBy(
    connection: Connection,
    delay: Duration,
    clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
): Connection = when (delay) {
    Duration.ZERO -> connection
    else -> DelayedConnection(delegate = connection, latency = delay, clock = clock, scope = this)
}

/**
 * Hands each frame of [delegate] over [latency] after it was sent, in order, in both directions. A frame does not
 * wait for the delay of the frame before it. [close] drops the frames still waiting.
 */
private class DelayedConnection(
    private val delegate: Connection,
    private val latency: Duration,
    private val clock: TimeSource.WithComparableMarks,
    scope: CoroutineScope,
) : Connection {
    private val closed = Job()
    private val outgoing = Channel<DelayedFrame>(capacity = WAITING_FRAMES_PER_DIRECTION)
    private val sender = scope.launch { sendWhenDue() }

    override val incoming: Flow<ByteArray> = channelFlow {
        val receiver = launch {
            delegate.incoming
                .map(::stamp)
                .buffer(capacity = WAITING_FRAMES_PER_DIRECTION)
                .collect { delayed -> send(element = delayed.awaitDue()) }
        }
        val closer = launch {
            closed.join()
            receiver.cancel()
        }
        receiver.join()
        closer.cancel()
    }.buffer(capacity = Channel.RENDEZVOUS)

    override suspend fun send(frame: ByteArray) {
        outgoing.send(element = stamp(frame = frame))
    }

    override fun close() {
        closed.complete()
        outgoing.close()
        sender.cancel()
        delegate.close()
    }

    private suspend fun sendWhenDue() {
        try {
            for (delayed in outgoing) delegate.send(frame = delayed.awaitDue())
        } catch (_: ClosedSendChannelException) {
        } finally {
            close()
        }
    }

    private fun stamp(frame: ByteArray) = DelayedFrame(frame = frame, due = clock.markNow() + latency)

    private suspend fun DelayedFrame.awaitDue(): ByteArray {
        delay(duration = -due.elapsedNow())
        return frame
    }
}

private class DelayedFrame(val frame: ByteArray, val due: ComparableTimeMark)
