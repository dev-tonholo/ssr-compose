package dev.tonholo.ssrcompose.samples.app.harness

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

internal data class WireTotals(val frames: Long, val bytes: Long) {
    operator fun minus(other: WireTotals) = WireTotals(frames = frames - other.frames, bytes = bytes - other.bytes)
}

/**
 * Frames and bytes that crossed every [CountingConnection] built with it. It may be used from any thread.
 * Each direction is one value, so a read never sees a frame without its bytes.
 */
internal class WireCounters {
    private val receivedTotals = MutableStateFlow(value = WireTotals(frames = 0, bytes = 0))
    private val sentTotals = MutableStateFlow(value = WireTotals(frames = 0, bytes = 0))

    val received: WireTotals get() = receivedTotals.value

    val sent: WireTotals get() = sentTotals.value

    fun onReceived(frame: ByteArray) {
        receivedTotals.update { totals -> totals.counting(frame = frame) }
    }

    fun onSent(frame: ByteArray) {
        sentTotals.update { totals -> totals.counting(frame = frame) }
    }
}

private fun WireTotals.counting(frame: ByteArray) = WireTotals(frames = frames + 1, bytes = bytes + frame.size)

/** Counts the frames that cross [delegate] and changes nothing else. */
internal class CountingConnection(
    private val delegate: Connection,
    private val counters: WireCounters,
) : Connection {
    override val incoming: Flow<ByteArray> = delegate.incoming.onEach { frame -> counters.onReceived(frame = frame) }

    override suspend fun send(frame: ByteArray) {
        counters.onSent(frame = frame)
        delegate.send(frame = frame)
    }

    override fun close() {
        delegate.close()
    }
}
