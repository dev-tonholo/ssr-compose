package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val BOXES_TO_ONE_LEVEL_UNDER = 62
private const val BOXES_TO_ONE_LEVEL_OVER = 63
private const val BOXES_TO_THREE_LEVELS_UNDER = 61

abstract class NestingDepthTest(private val codec: MessageCodec) {
    private val decorated = Decoration(background = DocumentColor(argb = 0xFF000000u))

    private var lastId = 0

    private fun box(children: List<DocumentNode> = emptyList(), decoration: Decoration? = null) = DocumentNode.Box(
        id = ++lastId,
        x = 0f,
        y = 0f,
        width = 1f,
        height = 1f,
        decoration = decoration,
        children = children,
    )

    private fun component(
        values: Map<String, DataValue> = emptyMap(),
        slots: Map<String, SlotContent> = emptyMap(),
    ) = DocumentNode.Component(
        id = ++lastId,
        x = 0f,
        y = 0f,
        width = 1f,
        height = 1f,
        maxWidth = null,
        maxHeight = null,
        name = "Card",
        values = values,
        slots = slots,
    )

    private fun screenInside(boxes: Int, leaf: DocumentNode) = ProducerMessage.Screen(
        screen = "home",
        revision = 1,
        pending = false,
        content = ScreenDocument(
            root = box(children = listOf((1 until boxes).fold(initial = leaf) { inner, _ -> box(listOf(inner)) })),
        ),
    )

    private fun decodes(frame: ByteArray): Boolean = try {
        codec.decodeProducerMessage(frame = frame)
        true
    } catch (_: MessageDecodingException) {
        false
    }

    @Test
    fun `given a frame at the depth limit, when checked and decoded, then both accept it`() {
        // Arrange
        val message = screenInside(boxes = BOXES_TO_ONE_LEVEL_UNDER, leaf = box(decoration = decorated))
        val frame = codec.encode(message = message)

        // Act
        val refused = codec.isNestedTooDeeply(frame = frame)

        // Assert
        assertFalse(actual = refused)
        assertEquals(expected = message, actual = codec.decodeProducerMessage(frame = frame))
    }

    @Test
    fun `given a frame one level past the limit, when checked and decoded, then both refuse it`() {
        // Arrange
        val frame = codec.encode(message = screenInside(boxes = BOXES_TO_ONE_LEVEL_OVER, leaf = box()))

        // Act
        val refused = codec.isNestedTooDeeply(frame = frame)

        // Assert
        assertTrue(actual = refused)
        assertFalse(actual = decodes(frame = frame))
    }

    @Test
    fun `given brackets, quotes and backslashes in a text, when checked, then they add no depth`() {
        // Arrange
        val brackets = "[{".repeat(n = MAX_NESTING_DEPTH)
        val text = '"' + brackets + '\\' + '"' + brackets + '\\'
        val leaf = component(values = mapOf(text to DataValue.Text(value = text)))
        val message = screenInside(boxes = 1, leaf = leaf)
        val frame = codec.encode(message = message)

        // Act
        val refused = codec.isNestedTooDeeply(frame = frame)

        // Assert
        assertFalse(actual = refused)
        assertEquals(expected = message, actual = codec.decodeProducerMessage(frame = frame))
    }

    @Test
    fun `given a list value that passes the limit, when checked, then it is refused`() {
        // Arrange
        val emptyList = DataValue.ListValue(items = emptyList())
        val nestedList = DataValue.ListValue(items = listOf(emptyList))
        val shallow = screenInside(boxes = BOXES_TO_THREE_LEVELS_UNDER, leaf = component(mapOf("items" to emptyList)))
        val deep = screenInside(boxes = BOXES_TO_THREE_LEVELS_UNDER, leaf = component(mapOf("items" to nestedList)))

        // Act
        val frames = listOf(shallow, deep).map { codec.encode(message = it) }
        val refused = frames.map { codec.isNestedTooDeeply(frame = it) }

        // Assert
        assertEquals(expected = listOf(false, true), actual = refused)
        assertEquals(expected = listOf(true, false), actual = frames.map { decodes(frame = it) })
    }

    @Test
    fun `given a slot that passes the limit, when checked, then it is refused`() {
        // Arrange
        val emptySlot = SlotContent(width = 1f, height = 1f, nodes = emptyList())
        val filledSlot = SlotContent(width = 1f, height = 1f, nodes = listOf(component()))
        val shallow = screenInside(
            boxes = BOXES_TO_THREE_LEVELS_UNDER,
            leaf = component(slots = mapOf("content" to emptySlot)),
        )
        val deep = screenInside(
            boxes = BOXES_TO_THREE_LEVELS_UNDER,
            leaf = component(slots = mapOf("content" to filledSlot)),
        )

        // Act
        val frames = listOf(shallow, deep).map { codec.encode(message = it) }
        val refused = frames.map { codec.isNestedTooDeeply(frame = it) }

        // Assert
        assertEquals(expected = listOf(false, true), actual = refused)
        assertEquals(expected = listOf(true, false), actual = frames.map { decodes(frame = it) })
    }
}

class JsonNestingDepthTest : NestingDepthTest(codec = MessageCodec.json())

class CborNestingDepthTest : NestingDepthTest(codec = MessageCodec.cbor())
