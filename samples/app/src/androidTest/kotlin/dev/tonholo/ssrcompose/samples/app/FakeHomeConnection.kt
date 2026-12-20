package dev.tonholo.ssrcompose.samples.app

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage

private const val WIDTH = 320f
private const val HEIGHT = 160f
private const val ROW_HEIGHT = 56f
private const val SLOT_WIDTH = WIDTH / 2
internal const val HOME_SLOT_TEXT = "Server slot"

/** Sends a home document after accepting the consumer introduction. */
@OptIn(InternalSsrComposeApi::class)
internal class FakeHomeConnection(title: String, count: Long) : FakeServerConnection() {
    private val document = homeDocument(title = title, count = count)

    override suspend fun onMessage(message: ConsumerMessage) {
        if (message is ConsumerMessage.OpenScreen) {
            deliver(
                message = ProducerMessage.Screen(
                    screen = message.screen,
                    revision = 1L,
                    pending = false,
                    content = document,
                ),
            )
        }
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
