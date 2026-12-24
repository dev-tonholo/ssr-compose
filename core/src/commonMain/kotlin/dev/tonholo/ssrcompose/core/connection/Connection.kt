package dev.tonholo.ssrcompose.core.connection

import kotlinx.coroutines.flow.Flow

/**
 * A way to move frames between consumer and producer. It delivers frames in order and without loss, or it ends.
 * The caller that opens a connection closes it, for example with `use { }`.
 */
public interface Connection : AutoCloseable {
    /**
     * Frames from the other end, in order. The flow completes when the connection ends.
     * The app collects it off the main thread.
     */
    public val incoming: Flow<ByteArray>

    /** The app calls it off the main thread, one frame at a time. */
    public suspend fun send(frame: ByteArray)

    /** Starts closing the connection without waiting for it to finish. */
    override fun close()
}
