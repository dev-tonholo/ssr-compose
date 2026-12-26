package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.Splice
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured
import dev.tonholo.ssrcompose.core.testing.RandomDocuments
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val RANDOM_CASES = 500
private const val OTHER_DENSITY = 4f
private const val OTHER_DENSITY_EVERY = 10
private const val UNMEASURABLE_SIDE_DP = 1_000_000f
private const val SHELF_ID = 10_001
private const val SPARE_SHELF_ID = 10_002
private const val SHELF_CARD_ID = 10_003

class PatchedDocumentAssemblyTest {
    @Test
    fun `given a random document and a patch, when assembled, then its indexes equal the reconciler's`() {
        // Arrange
        val cases = (0 until RANDOM_CASES).flatMap { seed -> randomCases(seed = seed) }

        // Act
        val results = cases.map { case ->
            PatchedDocumentAssembly.assemble(
                held = case.held,
                patch = case.patch,
                density = case.density,
                pending = true,
            )
        }

        // Assert
        cases.zip(other = results).forEach { [case, actual] ->
            val expected = DocumentReconciler.reconcile(
                held = case.held,
                received = case.whole,
                density = case.density,
                pending = true,
            )
            assertSameResult(expected = expected, actual = actual, case = case.name)
        }
    }

    @Test
    fun `given a pending patch, when assembled, then its confirmed form equals the whole document's`() {
        // Arrange
        val inner = card(id = 4, measured = false)
        val outer = card(id = 3, "body" to listOf(inner), measured = false)
        val held = held(document = documentOf(box(id = 2)))
        val patch = DocumentPatch(lists = listOf(insert(parent = 2, node = outer)))

        // Act
        val result = PatchedDocumentAssembly.assemble(
            held = held,
            patch = patch,
            density = PLAIN_DENSITY,
            pending = true,
        )

        // Assert
        val confirmed = requireNotNull(result.confirmed)
        assertEquals(
            expected = documentOf(box(id = 2, outer)).withEveryComponentMeasured(),
            actual = confirmed.document,
        )
        assertEquals(
            expected = listOf(true, true),
            actual = listOf(3, 4).map { id -> confirmed.componentsById.getValue(key = id).measured },
        )
        assertEquals(expected = emptyList(), actual = confirmed.askedIds)
    }

    @Test
    fun `given a patch of one text, when assembled, then an unchanged scroll keeps its index object`() {
        // Arrange
        val held = held(document = documentOf(scroll(id = 2, text(id = 3)), scroll(id = 4, text(id = 5))))
        val patch = DocumentPatch(nodes = listOf(text(id = 3, text = "New")))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        assertSame(expected = held.scrollIndexes[4], actual = result.applied.scrollIndexes[4])
        assertSame(expected = held.scrollIndexes[2], actual = result.applied.scrollIndexes[2])
        assertEquals(expected = setOf(ROOT_ID, 2, 3), actual = result.changes.changedNodes)
    }

    @Test
    fun `given a patch with a size Compose cannot hold, when assembled, then it is not measurable`() {
        // Arrange
        val held = held(document = documentOf(text(id = 2)))
        val huge = text(id = 2).copy(width = UNMEASURABLE_SIDE_DP, height = UNMEASURABLE_SIDE_DP)

        // Act
        val result = PatchedDocumentAssembly.assemble(
            held = held,
            patch = DocumentPatch(nodes = listOf(huge)),
            density = PLAIN_DENSITY,
        )

        // Assert
        assertFalse(actual = result.applied.measurable.isMeasurable)
    }

    @Test
    fun `given a component that moved and one that left, when assembled, then only the one that left is in leftIds`() {
        // Arrange
        val moved = card(id = 4)
        val held = held(document = documentOf(box(id = 2, moved, card(id = 5)), box(id = 3)))
        val patch = DocumentPatch(
            lists = listOf(cut(parent = 2, count = 2), insert(parent = 3, node = moved)),
        )

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        assertEquals(expected = setOf(5), actual = result.changes.leftComponentIds)
    }

    @Test
    fun `given a component with two empty slots, when a patch changes their order, then it is in the changes`() {
        // Arrange
        val held = held(document = documentOf(card(id = 2, "header" to emptyList(), "footer" to emptyList())))
        val reordered = card(id = 2, "footer" to emptyList(), "header" to emptyList())
        val patch = DocumentPatch(nodes = listOf(reordered))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(
            held = held,
            received = documentOf(reordered),
            density = PLAIN_DENSITY,
        )
        assertEquals(expected = expected.changes, actual = result.changes)
        assertTrue(actual = 2 in result.changes.changedComponentIds)
    }

    @Test
    fun `given a patch of one text, when assembled, then no child list of another box is read`() {
        // Arrange
        val counted = CountingChildren(children = listOf(text(id = 4), card(id = 5)))
        val other = box(id = 3).copy(children = counted)
        val held = held(document = documentOf(box(id = 2, text(id = 6)), other))
        val readsBefore = counted.reads

        // Act
        PatchedDocumentAssembly.assemble(
            held = held,
            patch = DocumentPatch(nodes = listOf(text(id = 6, text = "New"))),
            density = PLAIN_DENSITY,
        )

        // Assert
        assertEquals(expected = readsBefore, actual = counted.reads)
    }

    @Test
    fun `given an unchanged subtree that leaves a slot, when assembled, then its components have no slot parent`() {
        // Arrange
        val wrapper = box(id = 4, card(id = 5))
        val held = held(document = documentOf(card(id = 2, "body" to listOf(wrapper)), box(id = 3)))
        val patch = DocumentPatch(
            lists = listOf(cut(parent = 2, slot = "body"), insert(parent = 3, node = wrapper)),
        )

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        assertSame(expected = wrapper, actual = result.applied.nodesById[4])
        assertNull(actual = result.applied.slotParents[5])
    }

    @Test
    fun `given an unchanged scroll that leaves a slot, when assembled, then it has the reconciler's index`() {
        // Arrange
        val list = scroll(id = 4, text(id = 5))
        val held = held(document = documentOf(card(id = 2, "body" to listOf(list)), box(id = 3)))
        val patch = DocumentPatch(lists = listOf(cut(parent = 2, slot = "body"), insert(parent = 3, node = list)))
        val whole = documentOf(card(id = 2, "body" to emptyList()), box(id = 3, list))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "leaves a slot")
    }

    @Test
    fun `given an unchanged scroll that enters a slot, when assembled, then it has no index`() {
        // Arrange
        val list = scroll(id = 4, text(id = 5))
        val held = held(document = documentOf(card(id = 2, "body" to emptyList()), box(id = 3, list)))
        val patch = DocumentPatch(lists = listOf(cut(parent = 3), insert(parent = 2, node = list, slot = "body")))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        assertSame(expected = list, actual = result.applied.nodesById[4])
        assertTrue(actual = result.applied.scrollIndexes.isEmpty())
    }

    @Test
    fun `given a patch changing a text in a switcher's selected variant, when assembled, then switchers match`() {
        // Arrange
        val held = held(document = documentOf(switcherNode(id = 2, first = text(id = 3), second = text(id = 4))))
        val updated = text(id = 3, text = "Updated A")
        val patch = DocumentPatch(nodes = listOf(updated))
        val whole = documentOf(switcherNode(id = 2, first = updated, second = text(id = 4)))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "selected variant text")
    }

    @Test
    fun `given a patch changing a text in a switcher's other variant, when assembled, then switchers match`() {
        // Arrange
        val held = held(document = documentOf(switcherNode(id = 2, first = text(id = 3), second = text(id = 4))))
        val updated = text(id = 4, text = "Updated B")
        val patch = DocumentPatch(nodes = listOf(updated))
        val whole = documentOf(switcherNode(id = 2, first = text(id = 3), second = updated))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "other variant text")
    }

    @Test
    fun `given a patch that moves and resizes nothing, when assembled, then the switchers are not described again`() {
        // Arrange
        val held = held(document = documentOf(switcherNode(id = 2, first = text(id = 3), second = text(id = 4))))
        val patch = DocumentPatch(nodes = listOf(text(id = 3, text = "Updated A")))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        assertSame(expected = held.switchers, actual = result.applied.switchers)
    }

    @Test
    fun `given a patch that grows a node of a variant, when assembled, then switchers match the reconciler's`() {
        // Arrange
        val short = switcherNode(id = 2, first = text(id = 3), second = box(id = 4).copy(height = PATCH_ROW_HEIGHT_DP))
        val later = text(id = 5, y = PATCH_ROW_HEIGHT_DP)
        val grown = box(id = 4)
        val held = held(document = documentOf(short, later))
        val whole = documentOf(switcherNode(id = 2, first = text(id = 3), second = grown), later)

        // Act
        val result = PatchedDocumentAssembly.assemble(
            held = held,
            patch = DocumentPatch(nodes = listOf(grown)),
            density = PLAIN_DENSITY,
        )

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "grows a node of a variant")
    }

    @Test
    fun `given a patch that puts a later node before the switcher, when assembled, then switchers match`() {
        // Arrange
        val switcher = switcherNode(id = 2, first = text(id = 3), second = box(id = 4))
        val covered = text(id = 5, y = PATCH_ROW_HEIGHT_DP)
        val held = held(document = documentOf(switcher, covered))
        val moved = ChildListPatch(
            parent = ROOT_ID,
            splices = listOf(Splice(at = 0, insert = listOf(covered)), Splice(at = 1, remove = 1)),
        )
        val whole = documentOf(covered, switcher)

        // Act
        val result = PatchedDocumentAssembly.assemble(
            held = held,
            patch = DocumentPatch(lists = listOf(moved)),
            density = PLAIN_DENSITY,
        )

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "a later node goes before the switcher")
    }

    @Test
    fun `given a patch adding a switcher, when assembled, then switchers match the reconciler's`() {
        // Arrange
        val added = switcherNode(id = 3, first = text(id = 4), second = text(id = 5))
        val held = held(document = documentOf(box(id = 2)))
        val patch = DocumentPatch(lists = listOf(insert(parent = 2, node = added)))
        val whole = documentOf(box(id = 2, added))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "adds switcher")
    }

    @Test
    fun `given a patch removing a switcher, when assembled, then switchers match the reconciler's`() {
        // Arrange
        val held = held(
            document = documentOf(box(id = 2, switcherNode(id = 3, first = text(id = 4), second = text(id = 5)))),
        )
        val patch = DocumentPatch(lists = listOf(cut(parent = 2)))
        val whole = documentOf(box(id = 2))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "removes switcher")
    }

    @Test
    fun `given a patch moving a switcher, when assembled, then switchers match the reconciler's`() {
        // Arrange
        val moved = switcherNode(id = 4, first = text(id = 5), second = text(id = 6))
        val held = held(document = documentOf(box(id = 2, moved), box(id = 3)))
        val patch = DocumentPatch(lists = listOf(cut(parent = 2), insert(parent = 3, node = moved)))
        val whole = documentOf(box(id = 2), box(id = 3, moved))

        // Act
        val result = PatchedDocumentAssembly.assemble(held = held, patch = patch, density = PLAIN_DENSITY)

        // Assert
        val expected = DocumentReconciler.reconcile(held = held, received = whole, density = PLAIN_DENSITY)
        assertSameResult(expected = expected, actual = result, case = "moves switcher")
    }
}

private fun switcherNode(id: Int, first: DocumentNode, second: DocumentNode) = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = PATCH_ROW_HEIGHT_DP,
    selected = 0,
    largestWidth = ROOT_SIDE_DP,
    largestHeight = ROOT_SIDE_DP,
    variants = listOf(listOf(first), listOf(second)),
)

private class RandomCase(
    val name: String,
    val held: AppliedDocument,
    val patch: DocumentPatch,
    val whole: ScreenDocument,
    val density: Float,
)

/**
 * Two random changes, one on top of the other, and one swap of two slots that hold components: in a card that stays
 * for an even [seed], and in a card that goes to another parent for an odd one.
 */
private fun randomCases(seed: Int): List<RandomCase> {
    val random = RandomDocuments(seed = seed)
    val base = withShelf(document = random.document())
    val held = held(document = base)
    val density = if (seed % OTHER_DENSITY_EVERY == 0) OTHER_DENSITY else PLAIN_DENSITY
    val first = random.changed(base = base)
    val second = random.changed(base = first.result)
    val afterFirst = PatchedDocumentAssembly.assemble(held = held, patch = first.patch, density = density).applied
    return listOf(
        RandomCase(name = "seed $seed", held = held, patch = first.patch, whole = first.result, density = density),
        RandomCase(
            name = "second change of seed $seed",
            held = afterFirst,
            patch = second.patch,
            whole = second.result,
            density = density,
        ),
        slotSwap(seed = seed, held = held, base = base),
    )
}

private fun shelfCard(first: String, second: String): DocumentNode.Component {
    val slots = mapOf(
        "left" to listOf(card(id = 10_004, measured = false)),
        "right" to listOf(box(id = 10_005, card(id = 10_006))),
    )
    return card(
        id = SHELF_CARD_ID,
        first to slots.getValue(key = first),
        second to slots.getValue(key = second),
    )
}

private fun withShelf(document: ScreenDocument): ScreenDocument {
    val shelf = box(id = SHELF_ID, shelfCard(first = "left", second = "right"))
    val children = document.root.children + shelf + box(id = SPARE_SHELF_ID)
    return ScreenDocument(root = document.root.copy(children = children))
}

private fun slotSwap(seed: Int, held: AppliedDocument, base: ScreenDocument): RandomCase {
    val swapped = shelfCard(first = "right", second = "left")
    val stays = seed % 2 == 0
    val patch = if (stays) {
        DocumentPatch(nodes = listOf(swapped.asEntry()))
    } else {
        DocumentPatch(lists = listOf(cut(parent = SHELF_ID), insert(parent = SPARE_SHELF_ID, node = swapped)))
    }
    val children = base.root.children.map { child ->
        when (child.id) {
            SHELF_ID if stays -> box(id = SHELF_ID, swapped)
            SHELF_ID -> box(id = SHELF_ID)
            SPARE_SHELF_ID if !stays -> box(id = SPARE_SHELF_ID, swapped)
            else -> child
        }
    }
    val whole = ScreenDocument(root = base.root.copy(children = children))
    return RandomCase(
        name = "slot swap of seed $seed",
        held = held,
        patch = patch,
        whole = whole,
        density = PLAIN_DENSITY,
    )
}

private class CountingChildren(private val children: List<DocumentNode>) : AbstractList<DocumentNode>() {
    var reads = 0

    override val size: Int get() = children.size

    override fun get(index: Int): DocumentNode {
        reads++
        return children[index]
    }
}
