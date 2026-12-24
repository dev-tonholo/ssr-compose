package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

private const val AMPLE_DOCUMENT_BYTES = 1024 * 1024
private const val SMALL_DOCUMENT_BYTES = 2_400
private const val LONG_TEXT = 600
private const val LAST_REVISION = 43L
private const val OUTER_ID = 100
private const val INNER_ID = 101
private const val SIDE = 100f

class HeldDocumentTest {
    private val held = HeldDocument()
    private val encoding = ScreenEncoding(codec = codec, documentBytes = AMPLE_DOCUMENT_BYTES)

    @Test
    fun `given a declined screen, when the next one is sent, then the patch starts from the last shown one`() {
        // Arrange
        val first = shownFirst(document = screenOf(rows = textRows()))
        send(document = changedRow(text = "Second"), revision = NEXT_REVISION)
        held.acknowledged(shown = false)

        // Act
        val third = send(document = changedRow(text = "Third"), revision = LAST_REVISION)

        // Assert
        assertEquals(expected = BASE_REVISION, actual = patchMessage(screen = third).base)
        val bytes = first.screen.builtBytes.plusPatch(frameBytes = third.frame.size)
        assertEquals(expected = bytes, actual = third.screen.builtBytes)
        held.acknowledged(shown = true)
        assertEquals(expected = LAST_REVISION, actual = held.base?.revision)
    }

    @Test
    fun `given a patch that was sent, when it is shown, then the base holds the new document itself`() {
        // Arrange
        shownFirst(document = screenOf(rows = textRows()))
        val document = changedRow(text = "Second")
        assertIs<EncodedScreen.Patch>(value = send(document = document, revision = NEXT_REVISION))

        // Act
        held.acknowledged(shown = true)

        // Assert
        assertSame(expected = document, actual = held.base?.indexed?.document)
    }

    @Test
    fun `given a document held before OpenScreen, when the same document follows it, then it is sent whole`() {
        // Arrange
        val document = screenOf(rows = textRows())
        shownFirst(document = document)
        send(document = changedRow(text = "Second"), revision = NEXT_REVISION)

        // Act
        held.clear()
        held.acknowledged(shown = true)
        val reopened = send(document = document, revision = LAST_REVISION)

        // Assert
        assertIs<EncodedScreen.Whole>(value = reopened)
    }

    @Test
    fun `given a declined patch, when the next fits the size rule without it, then a patch is sent`() {
        // Arrange
        val small = ScreenEncoding(codec = codec, documentBytes = SMALL_DOCUMENT_BYTES)
        shownFirst(document = screenOf(rows = textRows()), with = small)
        val long = changedRow(text = "a".repeat(n = LONG_TEXT))
        val declined = send(document = long, revision = NEXT_REVISION, with = small)
        assertIs<EncodedScreen.Patch>(value = declined)
        held.acknowledged(shown = false)

        // Act
        val next = send(document = changedRow(text = "b".repeat(n = LONG_TEXT)), revision = LAST_REVISION, with = small)

        // Assert
        assertIs<EncodedScreen.Patch>(value = next)
    }

    @Test
    fun `given a patch that did not fit, when told twice, then the same revision is to be sent whole once`() {
        // Arrange
        shownFirst(document = screenOf(rows = textRows()))
        val fonts = FontBundleVersion(value = "fonts")
        held.clear()
        val whole = newFrame(document = screenOf(rows = textRows()), revision = BASE_REVISION).copy(fontVersion = fonts)
        held.sent(screen = sendable(encoding.encode(name = SCREEN_NAME, frame = whole, base = null)))
        held.acknowledged(shown = true)
        val patched = whole.copy(revision = NEXT_REVISION, document = changedRow(text = "Second"), pending = true)
        val patch = sendable(encoding.encode(name = SCREEN_NAME, frame = patched, base = held.base))
        assertIs<EncodedScreen.Patch>(value = patch)
        held.sent(screen = patch)

        // Act
        val first = held.patchNotApplied()
        val second = held.patchNotApplied()

        // Assert
        assertEquals(expected = patched, actual = first)
        assertNull(actual = second)
        assertNull(actual = held.base)
    }

    @Test
    fun `given a whole screen, when told that a patch did not fit, then nothing is sent again`() {
        // Arrange
        send(document = screenOf(rows = textRows()), revision = BASE_REVISION)

        // Act
        val again = held.patchNotApplied()

        // Assert
        assertNull(actual = again)
    }

    @Test
    fun `given a resent whole screen, when it is shown, then it is the base with the bytes of its own frame`() {
        // Arrange
        shownFirst(document = screenOf(rows = textRows()))
        send(document = changedRow(text = "Second"), revision = NEXT_REVISION)
        val again = assertNotNull(actual = held.patchNotApplied())

        // Act
        val whole = sendable(encoding.encode(name = SCREEN_NAME, frame = again, base = held.base))
        held.sent(screen = whole)
        held.acknowledged(shown = true)

        // Assert
        assertIs<EncodedScreen.Whole>(value = whole)
        assertEquals(expected = BuiltBytes(screen = whole.frame.size.toLong()), actual = held.base?.builtBytes)
        assertEquals(expected = NEXT_REVISION, actual = held.base?.revision)
    }

    @Test
    fun `given a pending screen with nested components, when shown, then the base has each one measured`() {
        // Arrange
        val inner = component(id = INNER_ID, nodes = textRows())
        val document = screenOf(rows = listOf(component(id = OUTER_ID, nodes = listOf(inner))))
        send(document = document, revision = BASE_REVISION, pending = true)

        // Act
        held.acknowledged(shown = true)

        // Assert
        assertEquals(expected = document.withEveryComponentMeasured(), actual = held.base?.indexed?.document)
    }

    private fun send(
        document: ScreenDocument,
        revision: Long,
        pending: Boolean = false,
        with: ScreenEncoding = encoding,
    ): EncodedScreen.Sendable {
        val frame = newFrame(document = document, revision = revision, pending = pending)
        val encoded = sendable(with.encode(name = SCREEN_NAME, frame = frame, base = held.base))
        held.sent(screen = encoded)
        return encoded
    }

    private fun shownFirst(document: ScreenDocument, with: ScreenEncoding = encoding): EncodedScreen.Sendable =
        send(document = document, revision = BASE_REVISION, with = with).also { held.acknowledged(shown = true) }
}

private fun sendable(encoded: EncodedScreen) = assertIs<EncodedScreen.Sendable>(value = encoded)

private fun patchMessage(screen: EncodedScreen.Sendable) =
    assertIs<ProducerMessage.ScreenPatch>(value = codec.decodeProducerMessage(frame = screen.frame))

private fun changedRow(text: String) =
    screenOf(rows = listOf(textRow(id = FIRST_ROW, text = text)) + textRows().drop(n = 1))

private fun component(id: Int, nodes: List<DocumentNode>) = DocumentNode.Component(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    maxWidth = SIDE,
    maxHeight = SIDE,
    name = "Card",
    slots = mapOf("content" to SlotContent(width = SIDE, height = SIDE, nodes = nodes)),
    measured = false,
)
