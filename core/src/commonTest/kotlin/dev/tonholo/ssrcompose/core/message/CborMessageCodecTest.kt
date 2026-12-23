package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeSemantics
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.internal.ProducerWireMessage
import dev.tonholo.ssrcompose.core.message.internal.toWire
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.elementNames

private const val VERY_DEEP = 100_000
private const val PAYLOAD_BYTES = 3_000
private const val ENVELOPE_BYTES = 100

class CborMessageCodecTest : MessageCodecContractTest(codec = MessageCodec.cbor()) {
    private val codec = MessageCodec.cbor()

    private val trigger = ConsumerMessage.Trigger(action = ActionId(value = "a"), arguments = emptyList())

    private fun consumerFailure(frame: ByteArray) = failureClassOf { codec.decodeConsumerMessage(frame = frame) }

    private fun triggerHolding(argument: ByteArray): ByteArray = CborBytes.sealed(
        type = "Trigger",
        "action" to CborBytes.text(value = "a"),
        "arguments" to CborBytes.array(argument),
    )

    @OptIn(ExperimentalSerializationApi::class)
    private fun typesOf(serializer: KSerializer<*>): Set<String> =
        serializer.descriptor.getElementDescriptor(index = 1).elementNames.toSet()

    private fun screenOf(vararg children: DocumentNode) = ProducerMessage.Screen(
        screen = "home",
        revision = 1,
        pending = false,
        content = ScreenDocument(
            root = DocumentNode.Box(id = 1, x = 0f, y = 0f, width = 1f, height = 1f, children = children.asList()),
        ),
    )

    private fun wholeFrames(): List<Pair<ByteArray, (ByteArray) -> Any>> {
        val consumer = EveryMessage.consumer.filter { it !is ConsumerMessage.Introduce }.map { message ->
            codec.encode(message = message) to { frame: ByteArray -> codec.decodeConsumerMessage(frame = frame) }
        }
        val producer = EveryMessage.producer.map { message ->
            codec.encode(message = message) to { frame: ByteArray -> codec.decodeProducerMessage(frame = frame) }
        }
        val first = codec.encodeFirstFrame(introduce = EveryMessage.introduce) to
            { frame: ByteArray -> codec.decodeFirstFrame(frame = frame) }
        return consumer + producer + first
    }

    @Test
    fun `given every message of both directions, when it is encoded then decoded with CBOR, then it is equal`() {
        // Arrange
        val later = EveryMessage.consumer.filter { it !is ConsumerMessage.Introduce }

        // Act
        val consumer = later.map { codec.decodeConsumerMessage(frame = codec.encode(message = it)) }
        val producer = EveryMessage.producer.map { codec.decodeProducerMessage(frame = codec.encode(message = it)) }
        val first = codec.decodeFirstFrame(frame = codec.encodeFirstFrame(introduce = EveryMessage.introduce))

        // Assert
        assertEquals(expected = later, actual = consumer)
        assertEquals(expected = EveryMessage.producer, actual = producer)
        assertEquals(expected = EveryMessage.introduce, actual = first)
        assertEquals(
            expected = typesOf(serializer = ConsumerMessage.serializer()),
            actual = EveryMessage.consumer.mapNotNull { it::class.simpleName }.toSet(),
        )
        assertEquals(
            expected = typesOf(serializer = ProducerWireMessage.serializer()),
            actual = EveryMessage.producer.mapNotNull { it.toWire()::class.simpleName }.toSet(),
        )
    }

    @Test
    fun `given objects that hold only defaults, when encoded then decoded, then they are not read as null`() {
        // Arrange
        val box = DocumentNode.Box(
            id = 2,
            x = 0f,
            y = 0f,
            width = 1f,
            height = 1f,
            decoration = Decoration(),
            semantics = NodeSemantics(),
        )
        val message = screenOf(box)

        // Act
        val actual = codec.decodeProducerMessage(frame = codec.encode(message = message))

        // Assert
        assertEquals(expected = message, actual = actual)
    }

    @Test
    fun `given bytes, when encoded with CBOR, then the frame carries them without growing them`() {
        // Arrange
        val bytes = ByteArray(size = PAYLOAD_BYTES) { index -> index.toByte() }
        val message = trigger.copy(arguments = listOf(DataValue.Bytes(value = bytes)))

        // Act
        val frame = codec.encode(message = message)

        // Assert
        assertTrue(actual = frame.size < PAYLOAD_BYTES + ENVELOPE_BYTES, message = "was ${frame.size}")
        assertEquals(expected = message, actual = codec.decodeConsumerMessage(frame = frame))
    }

    @Test
    fun `given a frame that carries NaN, when it is decoded with CBOR, then only a decoding error is thrown`() {
        // Arrange
        val marker = 1.5
        val component = DocumentNode.Component(
            id = 2,
            x = 0f,
            y = 0f,
            width = 1f,
            height = 1f,
            maxWidth = null,
            maxHeight = null,
            name = "Card",
            values = mapOf("ratio" to DataValue.DecimalNumber(value = marker)),
        )
        val frame = codec.encode(message = screenOf(component))
            .replacing(old = CborBytes.double(value = marker), new = CborBytes.double(value = Double.NaN))

        // Act
        val actual = failureClassOf { codec.decodeProducerMessage(frame = frame) }

        // Assert
        assertEquals(expected = MessageDecodingException::class, actual = actual)
    }

    @Test
    fun `given longs and ints at their limits, when encoded then decoded, then they are equal`() {
        // Arrange
        val longs = trigger.copy(
            arguments = listOf(Long.MIN_VALUE, -1L, 0L, Long.MAX_VALUE).map { DataValue.WholeNumber(value = it) },
        )
        val ints = ConsumerMessage.Switched(switcher = Int.MIN_VALUE, variant = Int.MAX_VALUE)

        // Act
        val actual = listOf(longs, ints).map { codec.decodeConsumerMessage(frame = codec.encode(message = it)) }

        // Assert
        assertEquals(expected = listOf(longs, ints), actual = actual)
    }

    @Test
    fun `given a whole number above Long, when it is decoded with CBOR, then only a decoding error is thrown`() {
        // Arrange
        val aboveLong = listOf(
            CborBytes.bytes(0x1B, 0x80, 0, 0, 0, 0, 0, 0, 0),
            CborBytes.bytes(0x3B, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF),
        )
        val marker = codec.encode(message = ConsumerMessage.ScreenApplied(revision = Long.MAX_VALUE, shown = true))
        val frames = aboveLong.map { number ->
            marker.replacing(old = CborBytes.long(value = Long.MAX_VALUE), new = number)
        }

        // Act
        val actual = frames.map { consumerFailure(frame = it) }

        // Assert
        assertEquals(expected = frames.map { MessageDecodingException::class }, actual = actual)
    }

    @Test
    fun `given empty arrays with definite lengths, when decoded with CBOR, then the message is equal`() {
        // Arrange
        val one = CborBytes.number(value = 1)
        val zero = CborBytes.float(value = 0f)
        val size = CborBytes.float(value = 1f)
        val none = CborBytes.bytes(CborBytes.NULL)
        val slot = CborBytes.map("width" to size, "height" to size, "nodes" to CborBytes.array())
        val component = CborBytes.sealed(
            type = "Component",
            "id" to CborBytes.number(value = 2),
            "x" to zero,
            "y" to zero,
            "width" to size,
            "height" to size,
            "maxWidth" to none,
            "maxHeight" to none,
            "name" to CborBytes.text(value = "Card"),
            "slots" to CborBytes.map("a" to slot, "b" to slot),
        )
        val root = CborBytes.sealed(
            type = "Box",
            "id" to one,
            "x" to zero,
            "y" to zero,
            "width" to size,
            "height" to size,
            "children" to CborBytes.array(component),
        )
        val frame = CborBytes.sealed(
            type = "Screen",
            "screen" to CborBytes.text(value = "home"),
            "revision" to one,
            "pending" to CborBytes.bytes(CborBytes.FALSE),
            "content" to CborBytes.map("root" to root),
        )
        val empty = SlotContent(width = 1f, height = 1f, nodes = emptyList())
        val expected = screenOf(
            DocumentNode.Component(
                id = 2,
                x = 0f,
                y = 0f,
                width = 1f,
                height = 1f,
                maxWidth = null,
                maxHeight = null,
                name = "Card",
                slots = mapOf("a" to empty, "b" to empty),
            ),
        )

        // Act
        val actual = codec.decodeProducerMessage(frame = frame)

        // Assert
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given every valid frame cut at every possible place, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val frames = wholeFrames()

        // Act
        val failures = frames.flatMap { (frame, decode) ->
            frame.indices.map { length -> failureClassOf { decode(frame.copyOf(newSize = length)) } }
        }

        // Assert
        assertEquals(expected = setOf(MessageDecodingException::class), actual = failures.toSet())
    }

    @Test
    fun `given valid frames with one byte changed, when decoded, then each gives a message or a decoding error`() {
        // Arrange
        val frames = wholeFrames()
        val changes = listOf<(Int) -> Int>(
            { it xor 0x01 },
            { it xor 0x20 },
            { it xor 0xE0 },
            { 0x00 },
            { 0x1B },
            { 0x9F },
            { 0xF6 },
            { 0xFF },
        )

        // Act
        val failures = frames.flatMap { (frame, decode) ->
            frame.indices.flatMap { index ->
                changes.map { change ->
                    val changed = frame.copyOf()
                    changed[index] = change(frame[index].toInt() and 0xFF).toByte()
                    failureClassOf { decode(changed) }
                }
            }
        }

        // Assert
        assertEquals(expected = setOf(null, MessageDecodingException::class), actual = failures.toSet())
    }

    @Test
    fun `given bytes after a complete message, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val frames = wholeFrames()

        // Act
        val failures = frames.flatMap { (frame, decode) ->
            listOf(CborBytes.bytes(0x00), CborBytes.bytes(CborBytes.BREAK), frame)
                .map { extra -> failureClassOf { decode(frame + extra) } }
        }

        // Assert
        assertEquals(expected = setOf(MessageDecodingException::class), actual = failures.toSet())
    }

    @Test
    fun `given JSON frames, when decoded with CBOR, then only a decoding error is thrown`() {
        // Arrange
        val json = MessageCodec.json()
        val consumer = json.encode(message = trigger)
        val producer = json.encode(message = EveryMessage.screen)

        // Act
        val failures = listOf(
            consumerFailure(frame = consumer),
            failureClassOf { codec.decodeProducerMessage(frame = producer) },
        )

        // Assert
        assertEquals(expected = List(size = 2) { MessageDecodingException::class }, actual = failures)
    }

    @Test
    fun `given wrong types, names, keys and fields, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val one = CborBytes.number(value = 1)
        val frames = listOf(
            one,
            CborBytes.array(),
            CborBytes.array(CborBytes.text(value = "Switched")),
            CborBytes.sealed(type = "Nothing"),
            CborBytes.sealed(type = "Switched", "switcher" to one),
            CborBytes.sealed(type = "Switched", "switcher" to one, "variant" to CborBytes.text(value = "1")),
            CborBytes.sealed(type = "Switched", "switcher" to one, "variant" to one, "extra" to one),
        )

        // Act
        val failures = frames.map { consumerFailure(frame = it) }

        // Assert
        assertEquals(expected = frames.map { MessageDecodingException::class }, actual = failures)
    }

    @Test
    fun `given a sealed value with a third item, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val name = CborBytes.text(value = "Switched")
        val chunkedName = CborBytes.bytes(CborBytes.INDEFINITE_TEXT) + name + CborBytes.bytes(CborBytes.BREAK)
        val entries = CborBytes.map("switcher" to CborBytes.number(value = 1), "variant" to CborBytes.number(value = 0))
        val third = CborBytes.number(value = 1)
        val indefinite = CborBytes.bytes(CborBytes.INDEFINITE_ARRAY) + name + entries + third +
            CborBytes.bytes(CborBytes.BREAK)
        val frames = listOf(
            CborBytes.array(name, entries, third),
            CborBytes.array(chunkedName, entries, third),
            indefinite,
        )

        // Act
        val actual = frames.map { consumerFailure(frame = it) }

        // Assert
        assertEquals(expected = frames.map { MessageDecodingException::class }, actual = actual)
    }

    @Test
    fun `given a text sent in chunks, when decoded, then the chunks are joined`() {
        // Arrange
        val chunks = CborBytes.bytes(CborBytes.INDEFINITE_TEXT) + CborBytes.text(value = "he") +
            CborBytes.text(value = "") + CborBytes.text(value = "llo") + CborBytes.bytes(CborBytes.BREAK)
        val frame = triggerHolding(argument = CborBytes.sealed(type = "Text", "value" to chunks))

        // Act
        val actual = codec.decodeConsumerMessage(frame = frame)

        // Assert
        assertEquals(expected = trigger.copy(arguments = listOf(DataValue.Text(value = "hello"))), actual = actual)
    }

    @Test
    fun `given very deep arrays and tags, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val definite = triggerHolding(
            argument = CborBytes.nested(
                levels = VERY_DEEP,
                open = CborBytes.bytes(0x82) + CborBytes.text(value = "List") + CborBytes.bytes(0xA1) +
                    CborBytes.text(value = "items") + CborBytes.bytes(0x81),
                middle = CborBytes.sealed(type = "None"),
            ),
        )
        val indefinite = triggerHolding(
            argument = CborBytes.nested(
                levels = VERY_DEEP,
                open = CborBytes.bytes(CborBytes.INDEFINITE_ARRAY) + CborBytes.text(value = "List") +
                    CborBytes.bytes(CborBytes.INDEFINITE_MAP) + CborBytes.text(value = "items") +
                    CborBytes.bytes(CborBytes.INDEFINITE_ARRAY),
                middle = CborBytes.sealed(type = "None"),
                close = CborBytes.bytes(CborBytes.BREAK, CborBytes.BREAK, CborBytes.BREAK),
            ),
        )
        val plain = CborBytes.nested(levels = VERY_DEEP, open = CborBytes.bytes(0x81), middle = CborBytes.number(1))
        val tags = CborBytes.nested(
            levels = VERY_DEEP,
            open = CborBytes.bytes(0xC1),
            middle = codec.encode(message = trigger),
        )

        // Act
        val failures = listOf(definite, indefinite, plain, tags).map { consumerFailure(frame = it) }

        // Assert
        assertEquals(expected = List(size = 4) { MessageDecodingException::class }, actual = failures)
    }

    @Test
    fun `given very deep arrays that look like sealed values, when checked and decoded, then both refuse them`() {
        // Arrange
        val frame = CborBytes.nested(
            levels = VERY_DEEP,
            open = CborBytes.bytes(0x82) + CborBytes.text(value = "a") + CborBytes.bytes(0xA1) +
                CborBytes.text(value = "k"),
            middle = CborBytes.number(value = 1),
        )

        // Act
        val refused = codec.isNestedTooDeeply(frame = frame)
        val failure = consumerFailure(frame = frame)

        // Assert
        assertEquals(expected = true, actual = refused)
        assertEquals(expected = MessageDecodingException::class, actual = failure)
    }

    @Test
    fun `given strings, arrays and maps that declare too much, when decoded, then only a decoding error is thrown`() {
        // Arrange
        val heads = listOf(0x5A, 0x7A, 0x9A, 0xBA).map { CborBytes.bytes(it, 0xFF, 0xFF, 0xFF, 0xFF) }
        val longHeads = listOf(0x5B, 0x7B, 0x9B, 0xBB)
            .map { CborBytes.bytes(it, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF) }
        val chunked = CborBytes.bytes(CborBytes.INDEFINITE_TEXT, 0x7A, 0x7F, 0xFF, 0xFF, 0xFF)
        val all = heads + longHeads + chunked
        val frames = all + all.map { triggerHolding(argument = it) }

        // Act
        val failures = frames.map { consumerFailure(frame = it) }

        // Assert
        assertEquals(expected = frames.map { MessageDecodingException::class }, actual = failures)
    }
}
