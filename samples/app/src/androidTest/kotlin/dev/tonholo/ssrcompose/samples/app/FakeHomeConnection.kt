package dev.tonholo.ssrcompose.samples.app

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

private const val WIDTH = 320f
private const val HEIGHT = 160f
private const val ROW_HEIGHT = 56f
private const val SLOT_WIDTH = WIDTH / 2
internal const val HOME_SLOT_TEXT = "Server slot"

/** Sends a home document after accepting the consumer introduction. */
@OptIn(InternalSsrComposeApi::class)
internal class FakeHomeConnection(title: String, count: Long) : Connection {
    private val document = homeDocument(title = title, count = count)
    private val codec = MessageCodec.json()
    private val inbox = Channel<ByteArray>(capacity = Channel.BUFFERED)
    private var introduced = false

    override val incoming = inbox.receiveAsFlow()

    override suspend fun send(frame: ByteArray) {
        if (!introduced) {
            codec.decodeFirstFrame(frame = frame)
            introduced = true
            deliver(
                message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion)),
            )
            return
        }

        when (val request = codec.decodeConsumerMessage(frame = frame)) {
            is ConsumerMessage.OpenScreen -> deliver(
                message = ProducerMessage.Screen(
                    screen = request.screen,
                    revision = 1L,
                    pending = false,
                    content = document,
                ),
            )
            else -> Unit
        }
    }

    private suspend fun deliver(message: ProducerMessage) {
        inbox.send(element = codec.encode(message = message))
    }

    override fun close() {
        inbox.close()
    }
}

@OptIn(InternalSsrComposeApi::class)
private fun homeDocument(title: String, count: Long) = ScreenDocument(
    root = DocumentNode.Box(
        id = 1,
        x = 0f,
        y = 0f,
        width = WIDTH,
        height = HEIGHT,
        children = listOf(
            DocumentNode.Component(
                id = 2,
                x = 0f,
                y = 0f,
                width = WIDTH,
                height = ROW_HEIGHT,
                maxWidth = WIDTH,
                maxHeight = HEIGHT,
                name = "ExpandablePanel",
                values = mapOf("title" to DataValue.Text(value = title)),
                slots = mapOf(
                    "content" to SlotContent(width = SLOT_WIDTH, height = ROW_HEIGHT, nodes = listOf(homeSlotText())),
                ),
            ),
            DocumentNode.Component(
                id = 3,
                x = 0f,
                y = ROW_HEIGHT,
                width = WIDTH,
                height = ROW_HEIGHT,
                maxWidth = WIDTH,
                maxHeight = HEIGHT,
                name = "Ticker",
                values = mapOf("count" to DataValue.WholeNumber(value = count)),
            ),
        ),
    ),
)

@OptIn(InternalSsrComposeApi::class)
private fun homeSlotText() = DocumentNode.Text(
    id = 4,
    x = 0f,
    y = 0f,
    width = SLOT_WIDTH,
    height = ROW_HEIGHT,
    text = HOME_SLOT_TEXT,
    style = TextStyleSpec(size = 14f, weight = 400, color = DocumentColor(argb = 0xFF000000u)),
)
