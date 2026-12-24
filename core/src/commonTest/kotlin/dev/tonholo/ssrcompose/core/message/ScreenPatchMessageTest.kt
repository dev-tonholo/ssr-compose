package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.Splice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val REVISION = 42L
private const val FRAME_REVISION = 2
private const val PARENT = 2
private const val BOXES_ONE_LEVEL_UNDER = 61
private const val BOXES_ONE_LEVEL_OVER = 62
private const val MINUS_ONE = 0x20
private const val BEYOND_ANY_POSITION = 100_001f

class ScreenPatchMessageTest {
    private val codec = MessageCodec.cbor()

    private fun patch(content: DocumentPatch) =
        ProducerMessage.ScreenPatch(revision = REVISION, base = REVISION - 1, pending = false, content = content)

    private fun box(id: Int, children: List<DocumentNode> = emptyList()) =
        DocumentNode.Box(id = id, x = 0f, y = 0f, width = 1f, height = 1f, children = children)

    private fun frameOf(vararg content: Pair<String, ByteArray>): ByteArray = CborBytes.sealed(
        type = "ScreenPatch",
        "revision" to CborBytes.number(value = FRAME_REVISION),
        "base" to CborBytes.number(value = FRAME_REVISION - 1),
        "pending" to CborBytes.bytes(CborBytes.FALSE),
        *content,
    )

    private fun boxBytes(width: Float = 1f): ByteArray = CborBytes.sealed(
        type = "Box",
        "id" to CborBytes.number(value = PARENT),
        "x" to CborBytes.float(value = 0f),
        "y" to CborBytes.float(value = 0f),
        "width" to CborBytes.float(value = width),
        "height" to CborBytes.float(value = 1f),
    )

    private fun entry(vararg fields: Pair<String, ByteArray>): ByteArray =
        CborBytes.map("parent" to CborBytes.number(value = PARENT), *fields)

    private fun splice(at: Int = 0, remove: Int = 1): ByteArray =
        CborBytes.map("at" to CborBytes.number(value = at), "remove" to CborBytes.number(value = remove))

    private fun splices(vararg items: ByteArray) = "splices" to CborBytes.array(*items)

    private fun run(vararg fields: Pair<String, ByteArray>) =
        "places" to CborBytes.array(CborBytes.map(*fields))

    private fun from(position: Int = 0) = "from" to CborBytes.number(value = position)

    private fun axis(name: String, vararg numbers: Float) =
        name to CborBytes.array(*numbers.map { CborBytes.float(value = it) }.toTypedArray())

    private fun lists(vararg entries: ByteArray) = "lists" to CborBytes.array(*entries)

    private fun nodes(vararg items: ByteArray) = "nodes" to CborBytes.array(*items)

    private fun assertUnreadable(frame: ByteArray) {
        assertFailsWith<MessageDecodingException> { codec.decodeProducerMessage(frame = frame) }
    }

    @Test
    fun `given a PatchNotApplied, when encoded then decoded with CBOR, then it is equal`() {
        // Arrange
        val message = ConsumerMessage.PatchNotApplied(revision = REVISION)

        // Act
        val actual = codec.decodeConsumerMessage(frame = codec.encode(message = message))

        // Assert
        assertEquals(expected = message, actual = actual)
    }

    @Test
    fun `given a ScreenPatch, when encoded then decoded with CBOR, then it is equal`() {
        // Arrange
        val row = box(id = 1014)
        val content = DocumentPatch(
            nodes = listOf(row),
            lists = listOf(
                ChildListPatch(
                    parent = 5,
                    splices = listOf(Splice(at = 1, remove = 2, insert = listOf(box(id = 3002)))),
                    places = listOf(Places(from = 2, x = listOf(1f), y = listOf(39f))),
                ),
                ChildListPatch(parent = 6, slot = "content", splices = listOf(Splice(at = 0, remove = 1))),
                ChildListPatch(parent = 7, variant = 1, places = listOf(Places(from = 0, y = listOf(2f)))),
            ),
        )
        val message = patch(content = content).copy(pending = true)

        // Act
        val actual = codec.decodeProducerMessage(frame = codec.encode(message = message))

        // Assert
        assertEquals(expected = message, actual = actual)
    }

    @Test
    fun `given nodes and lists beside the revision, when decoded, then they are the content of the patch`() {
        // Arrange
        val frame = frameOf(nodes(boxBytes()), lists(entry(splices(splice()))))

        // Act
        val actual = codec.decodeProducerMessage(frame = frame)

        // Assert
        val expected = ProducerMessage.ScreenPatch(
            revision = FRAME_REVISION.toLong(),
            base = FRAME_REVISION - 1L,
            pending = false,
            content = DocumentPatch(
                nodes = listOf(box(id = PARENT)),
                lists = listOf(ChildListPatch(parent = PARENT, splices = listOf(Splice(at = 0, remove = 1)))),
            ),
        )
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a patch nested past 128 levels, when decoded, then only one level less is readable`() {
        // Arrange
        val frames = listOf(BOXES_ONE_LEVEL_UNDER, BOXES_ONE_LEVEL_OVER).map { boxes ->
            val chain = (1 until boxes).fold(initial = box(id = boxes)) { inner, id -> box(id, listOf(inner)) }
            val splices = listOf(Splice(at = 0, insert = listOf(chain)))
            val content = DocumentPatch(lists = listOf(ChildListPatch(parent = PARENT, splices = splices)))
            codec.encode(message = patch(content = content))
        }

        // Act
        val (under, over) = frames

        // Assert
        codec.decodeProducerMessage(frame = under)
        assertUnreadable(frame = over)
    }

    @Test
    fun `given one node twice in nodes, when decoded, then it is unreadable`() {
        // Arrange
        val frame = frameOf(nodes(boxBytes(), boxBytes()))

        // Act and Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a patch with a child in nodes, when decoded, then it is unreadable`() {
        // Arrange
        val parent = CborBytes.sealed(
            type = "Box",
            "id" to CborBytes.number(value = 1),
            "x" to CborBytes.float(value = 0f),
            "y" to CborBytes.float(value = 0f),
            "width" to CborBytes.float(value = 1f),
            "height" to CborBytes.float(value = 1f),
            "children" to CborBytes.array(boxBytes()),
        )

        // Act
        val frame = frameOf(nodes(parent))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given one child list twice in lists, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry(splices(splice()))

        // Act
        val frame = frameOf(lists(list, list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a child list with nothing to do, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry()

        // Act
        val frame = frameOf(lists(list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a child list with a slot and a variant, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry(
            "slot" to CborBytes.text(value = "content"),
            "variant" to CborBytes.number(value = 0),
            splices(splice()),
        )

        // Act
        val frame = frameOf(lists(list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given splices that are not in order, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry(splices(splice(at = 4), splice(at = 0)))

        // Act
        val frame = frameOf(lists(list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given splices that overlap, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry(splices(splice(at = 0, remove = 3), splice(at = 2)))

        // Act
        val frame = frameOf(lists(list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a splice that removes and inserts nothing, when decoded, then it is unreadable`() {
        // Arrange
        val list = entry(splices(splice(remove = 0)))

        // Act
        val frame = frameOf(lists(list))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a splice at a negative position, when decoded, then it is unreadable`() {
        // Arrange
        val cut = CborBytes.map("at" to CborBytes.bytes(MINUS_ONE), "remove" to CborBytes.number(value = 1))

        // Act
        val frame = frameOf(lists(entry(splices(cut))))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a splice that removes a negative count, when decoded, then it is unreadable`() {
        // Arrange
        val cut = CborBytes.map(
            "at" to CborBytes.number(value = 0),
            "remove" to CborBytes.bytes(MINUS_ONE),
            "insert" to CborBytes.array(boxBytes()),
        )

        // Act
        val frame = frameOf(lists(entry(splices(cut))))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a run from a negative position, when decoded, then it is unreadable`() {
        // Arrange
        val places = run("from" to CborBytes.bytes(MINUS_ONE), axis(name = "y", 0f))

        // Act
        val frame = frameOf(lists(entry(places)))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a run with no axis, when decoded, then it is unreadable`() {
        // Arrange
        val places = run(from())

        // Act
        val frame = frameOf(lists(entry(places)))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a run with no numbers, when decoded, then it is unreadable`() {
        // Arrange
        val places = run(from(), axis(name = "y"))

        // Act
        val frame = frameOf(lists(entry(places)))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a run with axes of different lengths, when decoded, then it is unreadable`() {
        // Arrange
        val places = run(from(), axis(name = "x", 0f, 1f), axis(name = "y", 0f))

        // Act
        val frame = frameOf(lists(entry(places)))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a run with a position no node can have, when decoded, then it is unreadable`() {
        // Arrange
        val places = run(from(), axis(name = "y", BEYOND_ANY_POSITION))

        // Act
        val frame = frameOf(lists(entry(places)))

        // Assert
        assertUnreadable(frame = frame)
    }

    @Test
    fun `given a node with a negative width in nodes, when decoded, then it is unreadable`() {
        // Arrange
        val node = boxBytes(width = -1f)

        // Act
        val frame = frameOf(nodes(node))

        // Assert
        assertUnreadable(frame = frame)
    }
}
