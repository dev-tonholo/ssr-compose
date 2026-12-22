package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

private const val WAITING_FRAMES_PER_DIRECTION = 1_024
private const val BYTES_PER_MEBIBYTE = 1_024L * 1_024L
private const val WAITING_BYTES_PER_DIRECTION = 16 * BYTES_PER_MEBIBYTE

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
 * Runs [serve] with [connection] as seen over a network that is [delay] late. Returns after the frames that [serve]
 * sent are out and [connection] is closed. A cancel drops the frames still waiting.
 */
internal suspend fun serveOverDelayedNetwork(
    connection: Connection,
    delay: Duration,
    clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    serve: suspend (Connection) -> Unit,
): Unit = coroutineScope {
    val network = Job(parent = coroutineContext.job)
    val delayed = CoroutineScope(context = coroutineContext + network)
        .delayedBy(connection = connection, delay = delay, clock = clock)
    try {
        serve(delayed)
    } finally {
        delayed.close()
        network.complete()
        network.join()
    }
}

/**
 * Hands each frame of [delegate] over [latency] after it was sent, in order, in both directions. A frame does not
 * wait for the delay of the frame before it. [close] takes no more frames, sends the ones already taken when they
 * are due, and then closes [delegate]. A sender waits while 16 MiB of frames wait in its direction.
 */
private class DelayedConnection(
    private val delegate: Connection,
    private val latency: Duration,
    private val clock: TimeSource.WithComparableMarks,
    scope: CoroutineScope,
) : Connection {
    private val closed = Job()
    private val outgoingRoom = WaitingBytes(limit = WAITING_BYTES_PER_DIRECTION)
    private val outgoing = Channel<DelayedFrame>(
        capacity = WAITING_FRAMES_PER_DIRECTION,
        onUndeliveredElement = { outgoingRoom.giveBack(size = it.frame.size) },
    )

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { sendWhenDue() }
    }

    override val incoming: Flow<ByteArray> = channelFlow {
        val incomingRoom = WaitingBytes(limit = WAITING_BYTES_PER_DIRECTION)
        val receiver = launch {
            delegate.incoming
                .map { frame -> stamp(frame = frame).also { incomingRoom.take(size = frame.size) } }
                .buffer(capacity = WAITING_FRAMES_PER_DIRECTION)
                .collect { delayed ->
                    send(element = delayed.awaitDue())
                    incomingRoom.giveBack(size = delayed.frame.size)
                }
        }
        val closer = launch {
            closed.join()
            receiver.cancel()
        }
        receiver.join()
        closer.cancel()
    }.buffer(capacity = Channel.RENDEZVOUS)

    override suspend fun send(frame: ByteArray) {
        val delayed = stamp(frame = frame)
        outgoingRoom.take(size = frame.size)
        outgoing.send(element = delayed)
    }

    override fun close() {
        closed.complete()
        outgoing.close()
    }

    private suspend fun sendWhenDue() {
        try {
            for (delayed in outgoing) {
                delegate.send(frame = delayed.awaitDue())
                outgoingRoom.giveBack(size = delayed.frame.size)
            }
        } catch (_: ClosedSendChannelException) {
        } finally {
            close()
            while (outgoing.tryReceive().isSuccess) continue
            outgoingRoom.lift()
            delegate.close()
        }
    }

    private fun stamp(frame: ByteArray) = DelayedFrame(frame = frame, due = clock.markNow() + latency)

    private suspend fun DelayedFrame.awaitDue(): ByteArray {
        delay(duration = -due.elapsedNow())
        return frame
    }
}

private class DelayedFrame(val frame: ByteArray, val due: ComparableTimeMark)
