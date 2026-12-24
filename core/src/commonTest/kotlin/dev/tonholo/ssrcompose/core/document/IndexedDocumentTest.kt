package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.testing.RandomDocuments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val SEEDS = 300
private const val ROWS = 10_000
private const val FIRST_ROW_ID = 10
private const val CHANGED_ROW = 7

class IndexedDocumentTest {
    private val rows = (0 until 3).map { index ->
        box(id = 10 + index, y = index * 32f, children = listOf(text(id = 20 + index)))
    }

    private val scrolled = scroll(id = 2, children = rows)

    private val base = IndexedDocument.of(document = documentOf(scrolled))

    private fun rowOnTop(node: DocumentNode) = DocumentPatch(
        nodes = listOf(scrolled.copy(children = emptyList(), contentHeight = 128f)),
        lists = listOf(
            ChildListPatch(
                parent = 2,
                splices = listOf(Splice(at = 0, insert = listOf(box(id = 13, children = listOf(node))))),
                places = listOf(Places(from = 1, y = listOf(32f, 64f, 96f))),
            ),
        ),
    )

    @Test
    fun `given a document, when indexed, then each node has its parent and the root has none`() {
        // Arrange
        val document = documentOf(scrolled)

        // Act
        val indexed = IndexedDocument.of(document = document)

        // Assert
        val parents = mapOf(2 to 1, 10 to 2, 11 to 2, 12 to 2, 20 to 10, 21 to 11, 22 to 12)
        assertEquals(expected = parents, actual = indexed.parentsById)
        assertEquals(expected = parents.keys + ROOT_NODE_ID, actual = indexed.nodesById.keys)
    }

    @Test
    fun `given a row put on top, when patched, then the rows move down and the changed nodes are named`() {
        // Arrange
        val patch = rowOnTop(node = text(id = 23))

        // Act
        val patched = base.patched(patch = patch)

        // Assert
        val children = (patched.indexed.nodesById[2] as DocumentNode.Scroll).children
        val positions = listOf(13 to 0f, 10 to 32f, 11 to 64f, 12 to 96f)
        assertEquals(expected = positions, actual = children.map { it.id to it.y })
        assertEquals(expected = setOf(1, 2, 10, 11, 12, 13, 23), actual = patched.changedNodes.keys)
        assertEquals(expected = emptySet(), actual = patched.leftIds)
        assertFalse(actual = patched.changesOrder)
        assertSame(expected = rows[0].children, actual = (children[1] as DocumentNode.Box).children)
    }

    @Test
    fun `given a row with a component put on top, when patched, then the order changes`() {
        // Arrange
        val patch = rowOnTop(node = component(id = 23))

        // Act
        val patched = base.patched(patch = patch)

        // Assert
        assertTrue(actual = patched.changesOrder)
    }

    @Test
    fun `given a removed row, when patched, then it and its nodes left the indexes`() {
        // Arrange
        val patch = removing(parent = 2, at = 1)

        // Act
        val patched = base.patched(patch = patch)

        // Assert
        assertEquals(expected = setOf(11, 21), actual = patched.leftIds)
        assertEquals(expected = setOf(1, 2, 10, 12, 20, 22), actual = patched.indexed.nodesById.keys)
        assertEquals(expected = setOf(2, 10, 12, 20, 22), actual = patched.indexed.parentsById.keys)
        assertEquals(expected = setOf(1, 2), actual = patched.changedNodes.keys)
    }

    @Test
    fun `given a row moved to the end, when patched, then the held row is used and nothing left`() {
        // Arrange
        val patch = DocumentPatch(
            lists = listOf(
                ChildListPatch(
                    parent = 2,
                    splices = listOf(Splice(at = 0, remove = 1), Splice(at = 3, insert = listOf(rows[0].copy()))),
                ),
            ),
        )

        // Act
        val patched = base.patched(patch = patch)

        // Assert
        assertSame(expected = rows[0], actual = patched.indexed.nodesById[10])
        assertEquals(expected = setOf(1, 2), actual = patched.changedNodes.keys)
        assertEquals(expected = emptySet(), actual = patched.leftIds)
        assertEquals(expected = base.parentsById, actual = patched.indexed.parentsById)
    }

    @Test
    fun `given a change inside one slot, when patched, then the other slot is the same object`() {
        // Arrange
        val header = slot(nodes = listOf(text(id = 3)))
        val content = slot(nodes = listOf(text(id = 4)))
        val card = component(id = 2, slots = mapOf("header" to header, "content" to content))
        val held = IndexedDocument.of(document = documentOf(card))

        // Act
        val patched = held.patched(patch = DocumentPatch(nodes = listOf(text(id = 4, label = "new"))))

        // Assert
        val after = patched.indexed.nodesById[2] as DocumentNode.Component
        assertSame(expected = header, actual = after.slots["header"])
    }

    @Test
    fun `given a new content height of a scroll, when patched, then its children are not read`() {
        // Arrange
        val counted = FakeCountingChildren(children = rows)
        val list = scroll(id = 2, children = counted)
        val held = IndexedDocument.of(document = documentOf(list))
        counted.reads = 0

        // Act
        held.patched(patch = DocumentPatch(nodes = listOf(scroll(id = 2).copy(contentHeight = 200f))))

        // Assert
        assertEquals(expected = 0, actual = counted.reads)
    }

    @Test
    fun `given a change inside one slot, when patched, then the other slot is read once at most`() {
        // Arrange
        val counted = FakeCountingChildren(children = rows)
        val slots = mapOf("header" to slot(nodes = counted), "content" to slot(nodes = listOf(text(id = 4))))
        val held = IndexedDocument.of(document = documentOf(component(id = 2, slots = slots)))
        counted.reads = 0

        // Act
        held.patched(patch = DocumentPatch(nodes = listOf(text(id = 4, label = "new"))))

        // Assert
        assertTrue(actual = counted.reads <= rows.size, message = "Read ${counted.reads} times")
    }

    @Test
    fun `given a component's slots in a new order, when patched, then the order changes`() {
        // Arrange
        val header = "header" to slot()
        val content = "content" to slot()
        val card = component(id = 2, slots = mapOf(header, content))
        val held = IndexedDocument.of(document = documentOf(card))

        // Act
        val patched = held.patched(patch = DocumentPatch(nodes = listOf(card.copy(slots = mapOf(content, header)))))

        // Assert
        assertTrue(actual = patched.changesOrder)
    }

    @Test
    fun `given a switcher showing another variant, when patched, then the order changes`() {
        // Arrange
        val pages = switcher(id = 2, variants = listOf(emptyList(), emptyList()))
        val held = IndexedDocument.of(document = documentOf(pages))

        // Act
        val patched = held.patched(patch = DocumentPatch(nodes = listOf(pages.copy(selected = 1))))

        // Assert
        assertTrue(actual = patched.changesOrder)
    }

    @Test
    fun `given random changes, when patched, then the indexes are those of the whole document`() {
        // Arrange
        val cases = (1..SEEDS).map { seed ->
            val maker = RandomDocuments(seed = seed)
            val document = maker.document()
            document to maker.changed(base = document)
        }

        // Act
        val patched = cases.map { [document, change] ->
            IndexedDocument.of(document = document).patched(patch = change.patch)
        }

        // Assert
        cases.zip(other = patched).forEach { [case, result] ->
            val held = IndexedDocument.of(document = case.first)
            val whole = IndexedDocument.of(document = case.second.result)
            assertEquals(expected = whole.nodesById, actual = result.indexed.nodesById)
            assertEquals(expected = whole.parentsById, actual = result.indexed.parentsById)
            assertEquals(expected = held.nodesById.keys - whole.nodesById.keys, actual = result.leftIds)
            val notTheSame = result.indexed.nodesById.filter { [id, node] -> held.nodesById[id] !== node }
            assertEquals(expected = notTheSame.keys, actual = result.changedNodes.keys)
            notTheSame.forEach { [id, node] -> assertSame(expected = node, actual = result.changedNodes[id]) }
        }
    }

    @Test
    fun `given a patch of one text in 10,000 rows, when applied, then no other row is read`() {
        // Arrange
        val counted = (0 until ROWS).map { index ->
            val id = FIRST_ROW_ID + 2 * index
            FakeCountingChildren(children = listOf(text(id = id + 1)))
        }
        val countedRows = counted.mapIndexed { index, list -> box(id = FIRST_ROW_ID + 2 * index, children = list) }
        val document = documentOf(scroll(id = 2, children = countedRows))
        val held = IndexedDocument.of(document = document)
        counted.forEach { it.reads = 0 }
        val changed = text(id = FIRST_ROW_ID + 2 * CHANGED_ROW + 1, label = "new")

        // Act
        held.patched(patch = DocumentPatch(nodes = listOf(changed)))

        // Assert
        val read = counted.indices.filter { counted[it].reads > 0 }
        assertEquals(expected = listOf(CHANGED_ROW), actual = read)
    }
}

private class FakeCountingChildren(private val children: List<DocumentNode>) : AbstractList<DocumentNode>() {
    var reads = 0

    override val size: Int get() = children.size

    override fun get(index: Int): DocumentNode {
        reads++
        return children[index]
    }
}
