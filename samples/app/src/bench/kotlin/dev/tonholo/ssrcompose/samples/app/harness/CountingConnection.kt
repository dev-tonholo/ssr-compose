package dev.tonholo.ssrcompose.samples.app.harness

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext

internal data class WireTotals(val frames: Long, val bytes: Long) {
    operator fun minus(other: WireTotals) = WireTotals(frames = frames - other.frames, bytes = bytes - other.bytes)
}

/**
 * Frames and bytes that crossed every [CountingConnection] built with it.
 * Every update and every read runs on [owner], so a read never sees a frame without its bytes.
 */
internal class WireCounters(private val owner: CoroutineDispatcher = Dispatchers.Main.immediate) {
    private var receivedFrames = 0L
    private var receivedBytes = 0L
    private var sentFrames = 0L
    private var sentBytes = 0L

    suspend fun received() = withContext(owner) { WireTotals(frames = receivedFrames, bytes = receivedBytes) }

    suspend fun sent() = withContext(owner) { WireTotals(frames = sentFrames, bytes = sentBytes) }

    suspend fun onReceived(frame: ByteArray) = withContext(owner) {
        receivedFrames++
        receivedBytes += frame.size
    }

    suspend fun onSent(frame: ByteArray) = withContext(owner) {
        sentFrames++
        sentBytes += frame.size
    }
}

/** Counts the frames that cross [delegate] and changes nothing else. */
internal class CountingConnection(
    private val delegate: Connection,
    private val counters: WireCounters,
) : Connection {
    override val incoming: Flow<ByteArray> = delegate.incoming.onEach(counters::onReceived)

    override suspend fun send(frame: ByteArray) {
        counters.onSent(frame = frame)
        delegate.send(frame = frame)
    }

    override fun close() {
        delegate.close()
    }
}
