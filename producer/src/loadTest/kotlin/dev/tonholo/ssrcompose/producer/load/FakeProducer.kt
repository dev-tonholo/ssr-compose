package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow

private val emptyScreen = ProducerMessage.Screen(
    screen = LoadScreen.Empty.label,
    revision = 1,
    pending = false,
    content = ScreenDocument(
        root = DocumentNode.Box(
            id = 0,
            x = 0f,
            y = 0f,
            width = loadViewport.width,
            height = loadViewport.height,
        ),
    ),
)

/** Serves each fake app as [serveClient] says, and keeps the apps it was asked to serve. */
internal class FakeProducer(
    private val serveClient: suspend FakeProducer.(client: LoadClient) -> Unit = { client -> hold(client = client) },
) : Producer {
    override val events = MutableSharedFlow<ProducerEvent>(extraBufferCapacity = 1)
    val clients = mutableListOf<LoadClient>()

    override suspend fun serve(connection: Connection) {
        val client = connection as LoadClient
        clients.add(element = client)
        serveClient(client)
    }

    suspend fun show(client: LoadClient) {
        client.send(frame = MessageCodec.json().encode(message = emptyScreen))
    }

    /** Shows the empty screen and keeps the session open until it is cancelled. */
    suspend fun hold(client: LoadClient): Nothing {
        show(client = client)
        awaitCancellation()
    }
}
