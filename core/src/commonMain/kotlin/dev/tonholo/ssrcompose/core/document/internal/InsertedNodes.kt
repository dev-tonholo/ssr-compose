package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.MAX_NESTING_DEPTH

/**
 * The nodes the splices of a patch put in, by id, with the parent of each. A subtree that equals a removed one with
 * its id, slot order included, is that removed one.
 */
internal class InsertedNodes(
    private val base: Map<Int, DocumentNode>,
    private val removed: Map<Int, DocumentNode>,
) {
    val nodes = HashMap<Int, DocumentNode>()
    val parents = HashMap<Int, Int>()
    private val heldRoots = HashMap<Int, DocumentNode>()

    /** The node to put in the tree for [inserted]. */
    fun chosen(inserted: DocumentNode): DocumentNode = heldRoots[inserted.id] ?: inserted

    /** Takes in the subtree of [root], a new child of [parent] whose map is at [level] in a whole `Screen`. */
    fun add(root: DocumentNode, parent: Int, level: Int) {
        val pending = ArrayDeque(elements = listOf(Placed(node = root, parent = parent, level = level)))
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            requireRoom(node = next.node, level = next.level)
            val id = next.node.id
            val isFree = id !in base || id in removed
            fitsOnlyIf(condition = isFree && nodes.put(key = id, value = next.node) == null) {
                "The id $id is repeated"
            }
            parents[id] = next.parent
            val childLevel = next.level + childLevelOffset(parent = next.node)
            next.node.forEachChild { child ->
                pending.addLast(element = Placed(node = child, parent = id, level = childLevel))
            }
        }
        removed[root.id]?.takeIf { held -> isSameTree(first = held, second = root) }?.let { held -> keep(held = held) }
    }

    private fun keep(held: DocumentNode) {
        heldRoots[held.id] = held
        val pending = ArrayDeque(elements = listOf(held))
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            nodes[node.id] = node
            node.forEachChild { child -> pending.addLast(element = child) }
        }
    }

    private class Placed(val node: DocumentNode, val parent: Int, val level: Int)
}

/** Fails when [node], with its map at [level], nests deeper than a frame may. */
internal fun requireRoom(node: DocumentNode, level: Int) {
    fitsOnlyIf(condition = level + ownLevels(node = node) - 1 <= MAX_NESTING_DEPTH) {
        "The node ${node.id} nests deeper than $MAX_NESTING_DEPTH levels"
    }
}

/** Equality of two subtrees that, unlike `==`, also compares the order of slots. */
private fun isSameTree(first: DocumentNode, second: DocumentNode): Boolean {
    val pending = ArrayDeque(elements = listOf(first to second))
    var isSame = true
    while (isSame && pending.isNotEmpty()) {
        val [one, other] = pending.removeLast()
        val keys = one.childListKeys()
        isSame = keys == other.childListKeys() && one.emptied() == other.emptied() &&
            keys.all { key -> one.childList(key = key)?.size == other.childList(key = key)?.size }
        if (isSame) {
            keys.forEach { key ->
                pending.addAll(
                    elements = one.childList(key = key).orEmpty().zip(other = other.childList(key = key).orEmpty()),
                )
            }
        }
    }
    return isSame
}

private fun DocumentNode.emptied(): DocumentNode = withChildLists { emptyList() }
