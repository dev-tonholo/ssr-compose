package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** A patch that writes more of the nodes of the new document than this costs more than the whole screen. */
private const val MAX_WRITTEN_SHARE = 0.5f

/** The patch from [base] to [next], or null when the whole screen is cheaper. */
internal fun changesBetween(base: ScreenDocument, next: ScreenDocument): DocumentPatch? {
    if (base.root.id != next.root.id) return null
    val writable = (nodeCount(root = next.root) * MAX_WRITTEN_SHARE).toInt()
    return DocumentWalk(writable = writable).changes(base = base.root, next = next.root)
}

private fun nodeCount(root: DocumentNode): Int {
    var count = 0
    visitSubtree(root = root) {
        count++
        true
    }
    return count
}

/** Visits [root] and every node under it until [visit] answers false, which this then answers too. */
private fun visitSubtree(root: DocumentNode, visit: (DocumentNode) -> Boolean): Boolean {
    val pending = ArrayDeque<DocumentNode>()
    pending.add(element = root)
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        if (!visit(node)) return false
        node.childLists().forEach { list -> pending.addAll(elements = list.nodes) }
    }
    return true
}

private class DocumentWalk(private var writable: Int) {
    private val nodes = mutableListOf<DocumentNode>()
    private val lists = mutableListOf<ChildListPatch>()
    private val pairs = ArrayDeque<Pair<DocumentNode, DocumentNode>>()

    fun changes(base: DocumentNode, next: DocumentNode): DocumentPatch? {
        val isRootWritten = changeOf(old = base, new = next) == NodeChange.None || write(node = next)
        pairs.add(element = base to next)
        return if (isRootWritten && comparePairs()) DocumentPatch(nodes = nodes, lists = lists) else null
    }

    private fun comparePairs(): Boolean {
        while (pairs.isNotEmpty()) {
            val [old, new] = pairs.removeFirst()
            val isWithinLimit = new.childLists().all { list -> compare(old = old, parent = new.id, list = list) }
            if (!isWithinLimit) return false
        }
        return true
    }

    private fun compare(old: DocumentNode, parent: Int, list: ChildList): Boolean {
        val pairing = pairingOf(old = old.childrenIn(slot = list.slot, variant = list.variant), new = list.nodes)
        val moved = mutableListOf<ChildPair>()
        val isWithinLimit = pairing.splices.all { splice -> splice.insert.all(::writeSubtree) } &&
            pairing.kept.all { pair -> keep(pair = pair, moved = moved) }
        val places = placesOf(moved = moved)
        if (pairing.splices.isNotEmpty() || places.isNotEmpty()) {
            lists += ChildListPatch(
                parent = parent,
                slot = list.slot,
                variant = list.variant,
                splices = pairing.splices,
                places = places,
            )
        }
        return isWithinLimit
    }

    private fun keep(pair: ChildPair, moved: MutableList<ChildPair>): Boolean {
        pairs.add(element = pair.old to pair.new)
        return when (changeOf(old = pair.old, new = pair.new)) {
            NodeChange.OwnFields -> write(node = pair.new)
            NodeChange.Position -> moved.add(element = pair)
            NodeChange.None -> true
        }
    }

    private fun write(node: DocumentNode): Boolean {
        nodes += node.withoutChildren()
        return spendOne()
    }

    private fun writeSubtree(root: DocumentNode): Boolean = visitSubtree(root = root) { spendOne() }

    private fun spendOne(): Boolean {
        writable--
        return writable >= 0
    }
}

private enum class NodeChange {
    None,
    Position,
    OwnFields,
}

private fun changeOf(old: DocumentNode, new: DocumentNode): NodeChange {
    val before = old.withoutChildren()
    val after = new.withoutChildren()
    return when {
        old.slotNames() != new.slotNames() -> NodeChange.OwnFields
        before == after -> NodeChange.None
        before.movedTo(x = after.x, y = after.y) == after -> NodeChange.Position
        else -> NodeChange.OwnFields
    }
}

/** `equals` of a map ignores order, and the order of the slots is part of the document. */
private fun DocumentNode.slotNames(): List<String> =
    if (this is DocumentNode.Component) slots.keys.toList() else emptyList()

private fun DocumentNode.withoutChildren(): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(children = emptyList())
    is DocumentNode.Text -> this
    is DocumentNode.Scroll -> copy(children = emptyList())
    is DocumentNode.Switcher -> copy(variants = variants.map { emptyList() })
    is DocumentNode.Component -> copy(slots = slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) })
}

private fun DocumentNode.movedTo(x: Float, y: Float): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(x = x, y = y)
    is DocumentNode.Text -> copy(x = x, y = y)
    is DocumentNode.Scroll -> copy(x = x, y = y)
    is DocumentNode.Switcher -> copy(x = x, y = y)
    is DocumentNode.Component -> copy(x = x, y = y)
}
