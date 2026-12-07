package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.connection.Connection
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readBytes
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map

/** Adapts one Ktor session to the producer transport. */
internal class WebSocketConnection(private val session: WebSocketSession) : Connection {
    override val incoming = session.incoming.consumeAsFlow().filterIsInstance<Frame.Binary>().map { it.readBytes() }

    override suspend fun send(frame: ByteArray) {
        session.outgoing.send(Frame.Binary(fin = true, data = frame))
    }

    override fun close() {
        session.outgoing.close()
    }
}
