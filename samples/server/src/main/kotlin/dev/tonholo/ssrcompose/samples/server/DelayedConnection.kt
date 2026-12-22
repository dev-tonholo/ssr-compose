package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

private const val WAITING_FRAMES_PER_DIRECTION = 1_024
private const val BYTES_PER_MEBIBYTE = 1_024L * 1_024L
private const val WAITING_BYTES_PER_DIRECTION = 16 * BYTES_PER_MEBIBYTE

private fun roomOfOneDirection() =
    WaitingRoom(maxFrames = WAITING_FRAMES_PER_DIRECTION, maxBytes = WAITING_BYTES_PER_DIRECTION)

/** [connection] as seen over a network that is [delay] late in each direction. No delay gives [connection] back. */
internal fun CoroutineScope.delayedBy(
    connection: Connection,
    delay: Duration,
    time: NetworkTime = NetworkTime(),
): Connection = when (delay) {
    Duration.ZERO -> connection
    else -> DelayedConnection(delegate = connection, latency = delay, time = time, scope = this)
}

/**
 * Runs [serve] with [connection] as seen over a network that is [delay] late. Returns after the frames that [serve]
 * sent are out and [connection] is closed. A cancel drops the frames still waiting.
 */
internal suspend fun serveOverDelayedNetwork(
    connection: Connection,
    delay: Duration,
    time: NetworkTime = NetworkTime(),
    serve: suspend (Connection) -> Unit,
): Unit = coroutineScope {
    val network = Job(parent = coroutineContext.job)
    val delayed = CoroutineScope(context = coroutineContext + network)
        .delayedBy(connection = connection, delay = delay, time = time)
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
 * are due, and then closes [delegate]. A sender waits while 1,024 frames or 16 MiB wait in its direction, and a close
 * refuses it. [delegate] is read until it is closed, and what arrives after a [close] is dropped: Ktor closes a web
 * socket when a frame arrives that nobody can read, and the frames still to be sent would be lost.
 */
private class DelayedConnection(
    private val delegate: Connection,
    private val latency: Duration,
    private val time: NetworkTime,
    scope: CoroutineScope,
) : Connection {
    private val closed = Job()
    private val outgoingRoom = roomOfOneDirection()
    private val outgoing = Channel<DelayedFrame>(capacity = Channel.UNLIMITED)
    private val incomingRoom = roomOfOneDirection()
    private val arrived = Channel<DelayedFrame>(capacity = Channel.UNLIMITED)
    private val reading = scope.launch(start = CoroutineStart.UNDISPATCHED) { readDelegate() }

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { sendWhenDue() }
    }

    override val incoming: Flow<ByteArray> = channelFlow {
        val receiver = launch {
            for (delayed in arrived) {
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
        outgoing.trySend(element = delayed).getOrThrow()
    }

    override fun close() {
        closed.complete()
        outgoing.close()
        outgoingRoom.lift()
        arrived.cancel()
        incomingRoom.lift()
    }

    private suspend fun readDelegate() = delegate.incoming
        .onCompletion { cause -> arrived.close(cause = cause) }
        .catch { }
        .collect { frame ->
            val delayed = stamp(frame = frame)
            incomingRoom.take(size = frame.size)
            arrived.trySend(element = delayed)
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
            delegate.close()
            reading.cancel()
        }
    }

    private fun stamp(frame: ByteArray) = DelayedFrame(frame = frame, due = time.clock.markNow() + latency)

    private suspend fun DelayedFrame.awaitDue(): ByteArray {
        time.wait(-due.elapsedNow())
        return frame
    }
}

private class DelayedFrame(val frame: ByteArray, val due: ComparableTimeMark)
