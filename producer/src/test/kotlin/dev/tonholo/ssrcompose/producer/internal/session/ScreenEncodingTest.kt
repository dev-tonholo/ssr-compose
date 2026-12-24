package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.Splice
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

internal const val SCREEN_NAME = "home"
internal const val BASE_REVISION = 41L
internal const val NEXT_REVISION = 42L
internal const val FIRST_ROW = 10
internal const val ROWS = 8
private const val ROOT_ID = 1
private const val SIDE = 400f
private const val ROW_HEIGHT = 9f
private const val FONT_SIZE = 14f
private const val FONT_WEIGHT = 400
private const val BLACK = 0xFF000000u
private const val MIB = 1024 * 1024
private const val ROOMY_DOCUMENT_BYTES = 32 * MIB
private const val LARGE_TEXT = 3 * MIB
private const val CHAIN_LENGTH = 61
private const val CHAIN_ID = 1_000
private const val FILLER_ROWS = 200

internal val codec = MessageCodec.json()

class ScreenEncodingTest {
    private val encoding = ScreenEncoding(codec = codec, documentBytes = ROOMY_DOCUMENT_BYTES)

    @Test
    fun `given a base, when one text changes, then a patch from it is encoded`() {
        // Arrange
        val base = heldScreen(document = screenOf(rows = textRows()))
        val next = screenOf(rows = textRows().retitled(count = 1))
        val frame = newFrame(document = next, pending = true)

        // Act
        val encoded = encoding.encode(name = SCREEN_NAME, frame = frame, base = base)

        // Assert
        val patch = assertIs<EncodedScreen.Patch>(value = encoded)
        val message = assertIs<ProducerMessage.ScreenPatch>(value = codec.decodeProducerMessage(frame = patch.frame))
        assertEquals(expected = BASE_REVISION, actual = message.base)
        assertTrue(actual = message.pending)
        assertEquals(expected = next, actual = patch.screen.indexed.document)
        val bytes = base.builtBytes.plusPatch(frameBytes = patch.frame.size)
        assertEquals(expected = bytes, actual = patch.screen.builtBytes)
    }

    @Test
    fun `given a patch with a fault, when the check compares the result, then the whole screen is sent`() {
        // Arrange
        val faulty = ScreenEncoding(codec = codec, documentBytes = ROOMY_DOCUMENT_BYTES) { _, _ -> DocumentPatch() }
        val base = heldScreen(document = screenOf(rows = textRows()))
        val next = screenOf(rows = textRows().retitled(count = 1))

        // Act
        val encoded = faulty.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertEquals(expected = next, actual = wholeDocument(encoded = encoded))
    }

    @Test
    fun `given a patch that loses the order of slots, when checked, then the whole screen is sent`() {
        // Arrange
        val faulty = ScreenEncoding(codec = codec, documentBytes = ROOMY_DOCUMENT_BYTES) { _, _ -> DocumentPatch() }
        val base = heldScreen(document = screenOf(rows = listOf(component(slots = listOf("title", "content")))))
        val next = screenOf(rows = listOf(component(slots = listOf("content", "title"))))

        // Act
        val encoded = faulty.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertIs<EncodedScreen.Whole>(value = encoded)
    }

    @Test
    fun `given a patch that does not fit the base, when it is checked, then the whole screen is sent`() {
        // Arrange
        val splice = Splice(at = ROWS + 1, remove = 1)
        val misfit = DocumentPatch(lists = listOf(ChildListPatch(parent = ROOT_ID, splices = listOf(splice))))
        val faulty = ScreenEncoding(codec = codec, documentBytes = ROOMY_DOCUMENT_BYTES) { _, _ -> misfit }
        val base = heldScreen(document = screenOf(rows = textRows()))
        val next = screenOf(rows = textRows().retitled(count = 1))

        // Act
        val encoded = faulty.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertEquals(expected = next, actual = wholeDocument(encoded = encoded))
    }

    @Test
    fun `given a patch frame over 128 levels of a document that keeps them, when sent, then it is whole`() {
        // Arrange
        val filler = textRows(count = FILLER_ROWS)
        val base = heldScreen(document = screenOf(rows = filler))
        val next = screenOf(rows = filler + chain(length = CHAIN_LENGTH))

        // Act
        val encoded = encoding.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertEquals(expected = next, actual = wholeDocument(encoded = encoded))
    }

    @Test
    fun `given documentBytes over 8 MiB, when patches pass 8 MiB in all, then a whole screen is sent`() {
        // Arrange
        var base = heldScreen(document = screenOf(rows = textRows()))
        val documents = listOf("a", "b", "c").map { letter ->
            screenOf(rows = listOf(textRow(id = FIRST_ROW, text = letter.repeat(n = LARGE_TEXT))) + textRows().drop(n = 1))
        }

        // Act
        val kinds = documents.mapIndexed { index, document ->
            val frame = newFrame(document = document, revision = NEXT_REVISION + index)
            val encoded = assertIs<EncodedScreen.Sendable>(
                value = encoding.encode(name = SCREEN_NAME, frame = frame, base = base),
            )
            base = encoded.screen
            encoded::class
        }

        // Assert
        val expected = listOf(EncodedScreen.Patch::class, EncodedScreen.Patch::class, EncodedScreen.Whole::class)
        assertEquals(expected = expected, actual = kinds)
    }

    @Test
    fun `given a font version other than the base's, when a text changes, then the whole screen is sent`() {
        // Arrange
        val base = heldScreen(document = screenOf(rows = textRows()))
        val next = newFrame(document = screenOf(rows = textRows().retitled(count = 1)))
            .copy(fontVersion = FontBundleVersion(value = "other"))

        // Act
        val encoded = encoding.encode(name = SCREEN_NAME, frame = next, base = base)

        // Assert
        assertIs<EncodedScreen.Whole>(value = encoded)
    }

    @Test
    fun `given more than half of the nodes changed, when sent, then the whole screen is sent`() {
        // Arrange
        val base = heldScreen(document = screenOf(rows = textRows()))
        val next = screenOf(rows = textRows().retitled(count = ROWS - 1))

        // Act
        val encoded = encoding.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertEquals(expected = next, actual = wholeDocument(encoded = encoded))
    }

    @Test
    fun `given a patch whose bytes pass documentBytes, when sent, then the whole screen is sent`() {
        // Arrange
        val base = heldScreen(document = screenOf(rows = textRows()))
        val limited = ScreenEncoding(codec = codec, documentBytes = base.builtBytes.total.toInt() + ROWS)
        val next = screenOf(rows = textRows().retitled(count = 1))

        // Act
        val encoded = limited.encode(name = SCREEN_NAME, frame = newFrame(document = next), base = base)

        // Assert
        assertEquals(expected = next, actual = wholeDocument(encoded = encoded))
    }

    @Test
    fun `given a patch that fills the document limit exactly, when sent, then it stays a patch`() {
        // Arrange
        val base = heldScreen(document = screenOf(rows = textRows()))
        val frame = newFrame(document = screenOf(rows = textRows().retitled(count = 1)))
        val roomy = encoding.encode(name = SCREEN_NAME, frame = frame, base = base)
        val total = base.builtBytes.total.toInt() + assertIs<EncodedScreen.Patch>(value = roomy).frame.size
        val exact = ScreenEncoding(codec = codec, documentBytes = total)
        val short = ScreenEncoding(codec = codec, documentBytes = total - 1)

        // Act
        val fitting = exact.encode(name = SCREEN_NAME, frame = frame, base = base)
        val over = short.encode(name = SCREEN_NAME, frame = frame, base = base)

        // Assert
        assertIs<EncodedScreen.Patch>(value = fitting)
        assertIs<EncodedScreen.Whole>(value = over)
    }

    @Test
    fun `given a whole screen over documentBytes and no base, when encoded, then it is refused`() {
        // Arrange
        val limited = ScreenEncoding(codec = codec, documentBytes = ROWS)

        // Act
        val encoded = limited.encode(name = SCREEN_NAME, frame = newFrame(document = screenOf(rows = textRows())), base = null)

        // Assert
        assertIs<EncodedScreen.Refused>(value = encoded)
    }
}

internal fun textRow(id: Int, text: String = "Row $id") = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = ROW_HEIGHT,
    text = text,
    style = TextStyleSpec(size = FONT_SIZE, weight = FONT_WEIGHT, color = DocumentColor(argb = BLACK)),
)

internal fun textRows(count: Int = ROWS): List<DocumentNode.Text> = List(size = count) { textRow(id = FIRST_ROW + it) }

internal fun List<DocumentNode.Text>.retitled(count: Int): List<DocumentNode.Text> =
    mapIndexed { index, row -> if (index < count) row.copy(text = "${row.text}!") else row }

internal fun screenOf(rows: List<DocumentNode>) = ScreenDocument(
    root = DocumentNode.Box(id = ROOT_ID, x = 0f, y = 0f, width = SIDE, height = SIDE, children = rows),
)

internal fun newFrame(document: ScreenDocument, revision: Long = NEXT_REVISION, pending: Boolean = false) =
    ScreenFrame.Sent(revision = revision, document = document, pending = pending, fontVersion = null)

internal fun heldScreen(document: ScreenDocument) = HeldScreen(
    revision = BASE_REVISION,
    indexed = IndexedDocument.of(document = document),
    builtBytes = BuiltBytes(screen = wholeSize(document = document)),
    fontVersion = null,
)

private fun wholeSize(document: ScreenDocument): Long {
    val message =
        ProducerMessage.Screen(screen = SCREEN_NAME, revision = BASE_REVISION, pending = false, content = document)
    return codec.encode(message = message).size.toLong()
}

private fun wholeDocument(encoded: EncodedScreen): ScreenDocument {
    val whole = assertIs<EncodedScreen.Whole>(value = encoded)
    return assertIs<ProducerMessage.Screen>(value = codec.decodeProducerMessage(frame = whole.frame)).content
}

private fun component(slots: List<String>) = DocumentNode.Component(
    id = FIRST_ROW,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    maxWidth = SIDE,
    maxHeight = SIDE,
    name = "Card",
    slots = slots.associateWith { SlotContent(width = SIDE, height = ROW_HEIGHT, nodes = emptyList()) },
)

private fun chain(length: Int): DocumentNode {
    var node: DocumentNode = textRow(id = CHAIN_ID)
    repeat(times = length) { level ->
        node = DocumentNode.Box(
            id = CHAIN_ID + level + 1,
            x = 0f,
            y = 0f,
            width = SIDE,
            height = SIDE,
            children = listOf(node),
        )
    }
    return node
}
