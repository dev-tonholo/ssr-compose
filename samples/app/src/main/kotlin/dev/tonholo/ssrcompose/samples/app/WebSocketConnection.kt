package dev.tonholo.ssrcompose.samples.app

import dev.tonholo.ssrcompose.core.connection.Connection
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readBytes
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map

private const val SAMPLE_SERVER = "ws://127.0.0.1:8788"

/** Configures binary WebSockets for the local sample server. */
internal fun HttpClientConfig<*>.installSampleWebSockets() {
    install(WebSockets)
}

/** Opens a fresh connection to the local sample server. */
internal suspend fun HttpClient.openSampleConnection(): Connection =
    WebSocketConnection(session = webSocketSession(urlString = SAMPLE_SERVER))

/** Moves binary frames between the client socket and the consumer. */
internal class WebSocketConnection(private val session: WebSocketSession) : Connection {
    override val incoming = session.incoming.consumeAsFlow().filterIsInstance<Frame.Binary>().map { it.readBytes() }

    override suspend fun send(frame: ByteArray) {
        session.outgoing.send(Frame.Binary(fin = true, data = frame))
    }

    override fun close() {
        session.outgoing.close()
        session.cancel()
    }
}
