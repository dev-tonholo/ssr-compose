package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ScreenDocumentMessageTest {
    private val codec = MessageCodec.json()

    private fun decode(text: String): ProducerMessage = codec.decodeProducerMessage(frame = text.encodeToByteArray())

    private fun roundTrip(message: ProducerMessage): ProducerMessage =
        codec.decodeProducerMessage(frame = codec.encode(message = message))

    private fun screenHolding(node: DocumentNode) = ProducerMessage.Screen(
        screen = "home",
        revision = 4,
        pending = false,
        content = ScreenDocument(root = viewportBox(children = listOf(node))),
    )

    private fun viewportBox(children: List<DocumentNode>) = DocumentNode.Box(
        id = 1,
        x = 0f,
        y = 0f,
        width = VIEWPORT_WIDTH,
        height = VIEWPORT_HEIGHT,
        children = children,
    )

    private fun screenFrameHolding(node: JsonElement): String = buildJsonObject {
        put(key = "type", value = "Screen")
        put(key = "screen", value = "home")
        put(key = "revision", value = 4)
        put(key = "pending", value = false)
        put(key = "content", element = buildJsonObject { put(key = "root", element = viewportBoxFrame(node = node)) })
    }.toString()

    private fun viewportBoxFrame(node: JsonElement): JsonObject = buildJsonObject {
        put(key = "type", value = "Box")
        put(key = "id", value = 1)
        put(key = "x", value = 0f)
        put(key = "y", value = 0f)
        put(key = "width", value = VIEWPORT_WIDTH)
        put(key = "height", value = VIEWPORT_HEIGHT)
        put(key = "children", element = buildJsonArray { add(element = node) })
    }

    private fun style(size: Float, weight: Int, color: DocumentColor) =
        TextStyleSpec(size = size, weight = weight, color = color)

    @Test
    fun `given R20 example 2, when it is decoded, then it is the screen with one measured app component`() {
        // Arrange
        val frame = EXAMPLE_2
        val greeting = DocumentNode.Component(
            id = 7,
            x = INSET,
            y = INSET,
            width = CONTENT_WIDTH,
            height = 120f,
            maxWidth = CONTENT_WIDTH,
            maxHeight = null,
            minWidth = 0f,
            minHeight = 0f,
            measured = true,
            name = "Greeting",
            values = mapOf("title" to DataValue.Text(value = "Hi")),
        )
        val below = DocumentNode.Text(
            id = 8,
            x = INSET,
            y = 152f,
            width = CONTENT_WIDTH,
            height = 20f,
            text = "Below the app's card",
            style = style(size = BODY_FONT_SIZE, weight = REGULAR_WEIGHT, color = DocumentColor(argb = 0xFF000000u)),
        )
        val expected = ProducerMessage.Screen(
            screen = "home",
            revision = 2,
            pending = false,
            content = ScreenDocument(root = viewportBox(children = listOf(greeting, below))),
        )

        // Act
        val actual = decode(text = frame)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given R20 example 3's Section node inside a screen, when it is decoded, then its slot holds server content`() {
        // Arrange
        val frame = screenFrameHolding(node = Json.parseToJsonElement(string = EXAMPLE_3_NODE))
        val expected = screenHolding(node = exampleThreeSection())

        // Act
        val actual = decode(text = frame)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given each screen with app components, when it is encoded then decoded, then it is equal`() {
        // Arrange
        val screens = listOf(
            decode(text = EXAMPLE_2),
            screenHolding(node = exampleThreeSection()),
            screenHolding(node = unmeasuredCard()),
        )

        // Act
        val actual = screens.map { screen -> roundTrip(message = screen) }

        // Assert
        assertEquals(expected = screens, actual = actual)
    }

    @Test
    fun `given a slot with no space key, when decoded, then it has no space`() {
        // Arrange
        val frame = screenFrameHolding(node = Json.parseToJsonElement(string = DEFAULT_CARD_NODE))
        val expected = screenHolding(node = defaultCard())

        // Act
        val actual = decode(text = frame)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an unmeasured component, when decoded, then every field is read`() {
        // Arrange
        val frame = screenFrameHolding(node = Json.parseToJsonElement(string = UNMEASURED_NODE))
        val expected = screenHolding(node = unmeasuredCard())

        // Act
        val actual = decode(text = frame)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    private fun unmeasuredCard() = DocumentNode.Component(
        id = 7,
        x = INSET,
        y = INSET,
        width = 100f,
        height = 40f,
        minWidth = 100f,
        minHeight = 40f,
        maxWidth = 200f,
        maxHeight = 80f,
        measured = false,
        name = "Card",
        slots = mapOf(
            "content" to SlotContent(
                width = 90f,
                height = 30f,
                space = SlotSpace(minWidth = 50f, maxWidth = 90f, minHeight = 20f, maxHeight = 30f),
                nodes = emptyList(),
            ),
        ),
    )

    private fun defaultCard() = DocumentNode.Component(
        id = 7,
        x = 0f,
        y = 0f,
        width = 1f,
        height = 1f,
        maxWidth = null,
        maxHeight = null,
        name = "Card",
        slots = mapOf("content" to SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList())),
    )

    @Test
    fun `given a screen with no app component, when it is encoded, then its JSON has no new key`() {
        // Arrange
        val screen = ExampleOneScreen.message

        // Act
        val actual = codec.encode(message = screen).decodeToString()

        // Assert
        assertEquals(
            expected = Json.parseToJsonElement(string = ExampleOneScreen.FRAME),
            actual = Json.parseToJsonElement(string = actual),
        )
    }

    @Test
    fun `given a component and a slot at their defaults, when encoded, then the defaulted keys are left out`() {
        // Arrange
        val screen = screenHolding(node = defaultCard())
        val expected = screenFrameHolding(node = Json.parseToJsonElement(string = DEFAULT_CARD_NODE))

        // Act
        val actual = codec.encode(message = screen).decodeToString()

        // Assert
        assertEquals(
            expected = Json.parseToJsonElement(string = expected),
            actual = Json.parseToJsonElement(string = actual),
        )
    }

    @Test
    fun `given colors whose first hex digit is 0, when encoded then decoded, then each is equal`() {
        // Arrange
        val screens = listOf(TRANSPARENT, LOW_ALPHA).map { argb ->
            val style = style(size = BODY_FONT_SIZE, weight = REGULAR_WEIGHT, color = DocumentColor(argb = argb))
            screenHolding(node = plainText(style = style))
        }

        // Act
        val actual = screens.map { screen -> roundTrip(message = screen) }

        // Assert
        assertEquals(expected = screens, actual = actual)
    }

    private fun plainText(style: TextStyleSpec) = DocumentNode.Text(
        id = 5,
        x = INSET,
        y = INSET,
        width = CONTENT_WIDTH,
        height = 40f,
        text = "Served by the producer",
        style = style,
    )

    private fun exampleThreeSection(): DocumentNode.Component {
        val serverText = DocumentNode.Text(
            id = 11,
            x = 0f,
            y = 0f,
            width = SLOT_WIDTH,
            height = 20f,
            text = "Rendered by the server, inside the app's Section",
            style = style(size = BODY_FONT_SIZE, weight = REGULAR_WEIGHT, color = DocumentColor(argb = 0xFF000000u)),
        )
        val payButton = DocumentNode.Component(
            id = 12,
            x = 0f,
            y = 24f,
            width = 120f,
            height = 40f,
            maxWidth = SLOT_WIDTH,
            maxHeight = null,
            name = "PayButton",
            callbacks = mapOf("onClick" to ActionId(value = "a2")),
        )
        return DocumentNode.Component(
            id = 9,
            x = INSET,
            y = INSET,
            width = CONTENT_WIDTH,
            height = 160f,
            maxWidth = CONTENT_WIDTH,
            maxHeight = null,
            name = "Section",
            values = mapOf("title" to DataValue.Text(value = "Today")),
            slots = mapOf(
                "content" to SlotContent(
                    width = SLOT_WIDTH,
                    height = 64f,
                    space = SlotSpace(maxWidth = SLOT_WIDTH, maxHeight = null),
                    nodes = listOf(serverText, payButton),
                ),
            ),
        )
    }

    private companion object {
        const val VIEWPORT_WIDTH = 411.4f
        const val VIEWPORT_HEIGHT = 843.4f
        const val CONTENT_WIDTH = 379.4f
        const val SLOT_WIDTH = 347.4f
        const val INSET = 16f
        const val BODY_FONT_SIZE = 14f
        const val REGULAR_WEIGHT = 400
        const val TRANSPARENT = 0x00000000u
        const val LOW_ALPHA = 0x0A123456u

        // language=json
        const val EXAMPLE_2 = """{"type":"Screen","screen":"home","revision":2,"pending":false,"content":{"root":{"type":"Box","id":1,"x":0.0,"y":0.0,"width":411.4,"height":843.4,"children":[
  {"type":"Component","id":7,"x":16.0,"y":16.0,"width":379.4,"height":120.0,"maxWidth":379.4,"maxHeight":null,"name":"Greeting","values":{"title":{"type":"Text","value":"Hi"}}},
  {"type":"Text","id":8,"x":16.0,"y":152.0,"width":379.4,"height":20.0,"text":"Below the app's card","style":{"size":14.0,"weight":400,"color":"#FF000000"}}
]}}}"""

        // language=json
        const val DEFAULT_CARD_NODE = """{"type":"Component","id":7,"x":0.0,"y":0.0,"width":1.0,"height":1.0,"maxWidth":null,"maxHeight":null,"name":"Card","slots":{"content":{"width":0.0,"height":0.0,"nodes":[]}}}"""

        // language=json
        const val UNMEASURED_NODE = """{"type":"Component","id":7,"x":16.0,"y":16.0,"width":100.0,"height":40.0,"minWidth":100.0,"minHeight":40.0,"maxWidth":200.0,"maxHeight":80.0,"measured":false,"name":"Card","slots":{"content":{"width":90.0,"height":30.0,"space":{"minWidth":50.0,"maxWidth":90.0,"minHeight":20.0,"maxHeight":30.0},"nodes":[]}}}"""

        // language=json
        const val EXAMPLE_3_NODE = """{"type":"Component","id":9,"x":16.0,"y":16.0,"width":379.4,"height":160.0,"maxWidth":379.4,"maxHeight":null,"name":"Section","values":{"title":{"type":"Text","value":"Today"}},"slots":{"content":{"width":347.4,"height":64.0,"space":{"maxWidth":347.4,"maxHeight":null},"nodes":[
  {"type":"Text","id":11,"x":0.0,"y":0.0,"width":347.4,"height":20.0,"text":"Rendered by the server, inside the app's Section","style":{"size":14.0,"weight":400,"color":"#FF000000"}},
  {"type":"Component","id":12,"x":0.0,"y":24.0,"width":120.0,"height":40.0,"maxWidth":347.4,"maxHeight":null,"name":"PayButton","callbacks":{"onClick":"a2"}}
]}}}"""
    }
}
