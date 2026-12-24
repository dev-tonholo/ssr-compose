package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SEEDS = 500
private const val SEED = 7
private const val CHAIN_LENGTH = 200
private const val OTHER_SEED = 8

private enum class Seen {
    Content,
    Size,
    Measured,
    SlotSize,
    SlotSpace,
    LocalClick,
    ClickRetargeted,
    SlotOrder,
    SlotAdded,
    SlotRemoved,
    VariantAdded,
    VariantRemoved,
    NodeAdded,
    NodeRemoved,
    KindChanged,
    MovedInList,
    MovedToAnotherParent,
    OnlyMoved,
}

internal data class Held(val node: DocumentNode, val parent: Int, val list: String, val index: Int)

class RandomDocumentsTest {
    @Test
    fun `given one seed, when two makers run, then they make the same documents and changes`() {
        // Arrange
        val seeds = 1..SEEDS

        // Act
        val runs = List(size = 2) {
            seeds.map { seed ->
                val maker = RandomDocuments(seed = seed)
                val base = maker.document()
                val change = maker.changed(base = base)
                Triple(first = base, second = change.patch, third = change.result)
            }
        }

        // Assert
        val [first, second] = runs
        assertEquals(expected = first, actual = second)
    }

    @Test
    fun `given many seeds, when documents are changed, then every kind of change happens`() {
        // Arrange
        val makers = (1..SEEDS).map { seed -> RandomDocuments(seed = seed) }

        // Act
        val seen = makers.flatMapTo(destination = mutableSetOf()) { maker ->
            val base = maker.document()
            val change = maker.changed(base = base)
            val moves = listOf(Seen.OnlyMoved).filter { change.patch.lists.any { it.places.isNotEmpty() } }
            seenBetween(base = base, result = change.result) + moves
        }

        // Assert
        assertEquals(expected = Seen.entries.toSet(), actual = seen)
    }

    @Test
    fun `given a document of one maker, when a second maker changes it again and again, then each is a document`() {
        // Arrange
        val base = RandomDocuments(seed = SEED).document()
        val maker = RandomDocuments(seed = OTHER_SEED)

        // Act
        val results = generateSequence(seed = base) { maker.changed(base = it).result }.take(n = CHAIN_LENGTH).toList()

        // Assert
        assertEquals(expected = CHAIN_LENGTH, actual = results.size)
    }
}

private fun seenBetween(base: ScreenDocument, result: ScreenDocument): List<Seen> {
    val before = heldById(document = base)
    val after = heldById(document = result)
    val added = listOf(Seen.NodeAdded).filter { (after.keys - before.keys).isNotEmpty() }
    val removed = listOf(Seen.NodeRemoved).filter { (before.keys - after.keys).isNotEmpty() }
    val stayed = before.keys.intersect(other = after.keys)
    return added + removed + stayed.flatMap { id ->
        val old = before.getValue(key = id)
        val new = after.getValue(key = id)
        seenOfPlace(old = old, new = new) + seenOfNode(old = old.node, new = new.node) +
            seenOfClick(old = old.node, new = new.node)
    } + seenOfOrder(before = before, after = after, stayed = stayed)
}

private fun seenOfPlace(old: Held, new: Held): List<Seen> =
    listOf(Seen.MovedToAnotherParent).filter { old.parent != new.parent }

private fun seenOfClick(old: DocumentNode, new: DocumentNode): List<Seen> {
    val before = clickOf(node = old) as? Click.Local ?: return emptyList()
    val isRetargeted = old::class == new::class && clickOf(node = new) != before
    return listOfNotNull(Seen.LocalClick, Seen.ClickRetargeted.takeIf { isRetargeted })
}

private fun clickOf(node: DocumentNode): Click? = when (node) {
    is DocumentNode.Box -> node.click
    is DocumentNode.Text -> node.click
    is DocumentNode.Scroll, is DocumentNode.Switcher, is DocumentNode.Component -> null
}

private fun seenOfOrder(before: Map<Int, Held>, after: Map<Int, Held>, stayed: Set<Int>): List<Seen> {
    val inOneList = stayed.filter { id ->
        val old = before.getValue(key = id)
        val new = after.getValue(key = id)
        old.parent == new.parent && old.list == new.list
    }.groupBy { id -> before.getValue(key = id).let { it.parent to it.list } }
    val isReordered = inOneList.values.any { ids ->
        ids.sortedBy { before.getValue(key = it).index } != ids.sortedBy { after.getValue(key = it).index }
    }
    return listOf(Seen.MovedInList).filter { isReordered }
}

private fun seenOfNode(old: DocumentNode, new: DocumentNode): List<Seen> = when {
    old::class != new::class -> listOf(Seen.KindChanged)
    old is DocumentNode.Component && new is DocumentNode.Component -> seenOfComponent(old = old, new = new)
    old is DocumentNode.Switcher && new is DocumentNode.Switcher -> listOfNotNull(
        Seen.VariantAdded.takeIf { new.variants.size > old.variants.size },
        Seen.VariantRemoved.takeIf { new.variants.size < old.variants.size },
    )
    old is DocumentNode.Text && new is DocumentNode.Text -> listOfNotNull(
        Seen.Content.takeIf { old.text != new.text },
        Seen.Size.takeIf { old.width != new.width },
    )
    else -> emptyList()
}

private fun seenOfComponent(old: DocumentNode.Component, new: DocumentNode.Component): List<Seen> {
    val kept = old.slots.keys.intersect(other = new.slots.keys)
    return listOfNotNull(
        Seen.Measured.takeIf { old.measured != new.measured },
        Seen.SlotAdded.takeIf { (new.slots.keys - old.slots.keys).isNotEmpty() },
        Seen.SlotRemoved.takeIf { (old.slots.keys - new.slots.keys).isNotEmpty() },
        Seen.SlotOrder.takeIf { old.slots.keys.filter { it in kept } != new.slots.keys.filter { it in kept } },
        Seen.SlotSize.takeIf { kept.any { old.slots.getValue(key = it).width != new.slots.getValue(key = it).width } },
        Seen.SlotSpace.takeIf { kept.any { old.slots.getValue(key = it).space != new.slots.getValue(key = it).space } },
    )
}

internal fun heldById(document: ScreenDocument): Map<Int, Held> {
    val held = mutableMapOf<Int, Held>()
    val pending = ArrayDeque(elements = listOf(Held(node = document.root, parent = 0, list = "", index = 0)))
    while (pending.isNotEmpty()) {
        val next = pending.removeLast()
        held[next.node.id] = next
        childLists(node = next.node).forEach { [list, children] ->
            children.forEachIndexed { index, child ->
                pending.addLast(element = Held(node = child, parent = next.node.id, list = list, index = index))
            }
        }
    }
    return held
}

private fun childLists(node: DocumentNode): Map<String, List<DocumentNode>> = when (node) {
    is DocumentNode.Text -> emptyMap()
    is DocumentNode.Box -> mapOf("" to node.children)
    is DocumentNode.Scroll -> mapOf("" to node.children)
    is DocumentNode.Switcher -> node.variants.indices.associate { "$it" to node.variants[it] }
    is DocumentNode.Component -> node.slots.mapValues { [_, slot] -> slot.nodes }
}
