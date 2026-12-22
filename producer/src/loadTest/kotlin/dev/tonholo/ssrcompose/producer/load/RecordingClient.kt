package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import kotlinx.coroutines.channels.Channel

/** Keeps every frame the producer sends to [client]. */
internal class RecordingClient(private val client: LoadClient) : Connection by client {
    val frames = Channel<ByteArray>(capacity = Channel.UNLIMITED)

    override suspend fun send(frame: ByteArray) {
        frames.trySend(frame)
        client.send(frame = frame)
    }
}
