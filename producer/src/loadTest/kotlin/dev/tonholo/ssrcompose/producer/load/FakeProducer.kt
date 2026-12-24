package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

private const val TEXT_SIZE = 14f
private const val TEXT_WEIGHT = 400
private const val TEXT_COLOR = 0xFF000000u

private val style = TextStyleSpec(size = TEXT_SIZE, weight = TEXT_WEIGHT, color = DocumentColor(argb = TEXT_COLOR))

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

    /** The state that the rows screens of [showCounts] show. */
    val count = MutableStateFlow(value = 0)

    fun countUp(): Int = count.updateAndGet { it + 1 }

    override suspend fun serve(connection: Connection) {
        val client = connection as LoadClient
        clients.add(element = client)
        serveClient(client)
    }

    suspend fun show(client: LoadClient) {
        client.send(frame = CODEC.encode(message = emptyScreen))
    }

    suspend fun showRows(client: LoadClient, count: Int) {
        val texts = rowsScreenTexts(number = client.number, count = count).mapIndexed { index, text ->
            DocumentNode.Text(id = index + 1, x = 0f, y = 0f, width = 1f, height = 1f, text = text, style = style)
        }
        val root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = 1f, height = 1f, children = texts)
        val screen = emptyScreen.copy(screen = LoadScreen.Rows.label, content = ScreenDocument(root = root))
        client.send(frame = CODEC.encode(message = screen))
    }

    /** Shows the rows screen for every value of [count], each after [beforeChange], until it is cancelled. */
    suspend fun showCounts(client: LoadClient, beforeChange: suspend () -> Unit = {}): Nothing {
        count.collect { value ->
            if (value > 0) beforeChange()
            showRows(client = client, count = value)
        }
    }

    /** Shows the empty screen and keeps the session open until it is cancelled. */
    suspend fun hold(client: LoadClient): Nothing {
        show(client = client)
        awaitCancellation()
    }
}
