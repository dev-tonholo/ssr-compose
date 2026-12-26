package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.PatchDoesNotFitException
import dev.tonholo.ssrcompose.core.document.PatchedDocument

/**
 * Builds the indexes of a patched document from those of the held one. The result equals what
 * [DocumentReconciler] gives for the whole document, except that the order of the asked ids may differ.
 */
internal object PatchedDocumentAssembly {
    /** @throws PatchDoesNotFitException when [patch] does not fit [held]. */
    fun assemble(
        held: AppliedDocument,
        patch: DocumentPatch,
        density: Float,
        pending: Boolean = false,
    ): ReconcileResult {
        val patched = held.indexed.patched(patch = patch)
        val movesNodes = patch.lists.isNotEmpty() || patched.leftIds.isNotEmpty()
        val switchers = switchersOf(held = held, patched = patched, movesNodes = movesNodes)
        val result = assembled(held = held, patched = patched, switchers = switchers, density = density)
        return if (pending) result.copy(confirmed = result.applied.confirmedByPatching()) else result
    }
}

private fun assembled(
    held: AppliedDocument,
    patched: PatchedDocument,
    switchers: SwitcherDescription?,
    density: Float,
): ReconcileResult {
    val changedNodes = differingNodes(held = held, patched = patched)
    val nodesById = patched.indexed.nodesById
    val leftComponentIds = leftComponents(held = held, patched = patched)
    val componentsById = LinkedHashMap(held.componentsById)
    componentsById.keys.removeAll(leftComponentIds)
    patched.changedNodes.values.forEach { node ->
        if (node is DocumentNode.Component) componentsById[node.id] = node
    }
    val placed = PlacedIndexes(held = held, patched = patched).also { it.update() }
    val applied = AppliedDocument(
        indexed = patched.indexed,
        componentsById = componentsById,
        slotParents = placed.slotParents,
        askedIds = askedIds(held = held, patched = patched, leftComponentIds = leftComponentIds),
        drawOrder = if (patched.changesOrder) drawOrderOf(root = patched.indexed.document.root) else held.drawOrder,
        scrollIndexes = placed.scrollIndexes,
        measurable = checkMeasurable(
            held = held,
            density = density,
            changedNodes = changedNodes,
            nodesById = nodesById,
        ),
        switchers = switchers,
    )
    val changes = DocumentChanges(
        changedNodes = changedNodes,
        changedComponentIds = changedNodes.filterTo(destination = HashSet()) { id ->
            nodesById[id] is DocumentNode.Component
        },
        leftComponentIds = leftComponentIds,
    )
    return ReconcileResult(applied = applied, changes = changes)
}

/**
 * The nodes that are not equal to the held one with their id, slot order included, and every node above them.
 * The patched document can hold a new object for a node that is equal, which is left out here.
 */
private fun differingNodes(held: AppliedDocument, patched: PatchedDocument): Set<Int> {
    val differing = HashSet<Int>()
    patched.changedNodes.forEach { [id, node] ->
        if (node.differsItselfFrom(held = held.nodesById[id])) {
            var current: Int? = id
            while (current != null && differing.add(element = current)) {
                current = patched.indexed.parentsById[current]
            }
        }
    }
    return differing
}

/** Whether the fields of this node, or the ids in its child lists, differ from those of [held]. */
private fun DocumentNode.differsItselfFrom(held: DocumentNode?): Boolean =
    held == null || withoutChildren() != held.withoutChildren() || childIds() != held.childIds() ||
        slotNames() != held.slotNames()

private fun DocumentNode.withoutChildren(): DocumentNode = when (this) {
    is DocumentNode.Text -> this
    is DocumentNode.Box -> copy(children = emptyList())
    is DocumentNode.Scroll -> copy(children = emptyList())
    is DocumentNode.Switcher -> copy(variants = variants.map { emptyList() })
    is DocumentNode.Component -> copy(slots = slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) })
}

private fun DocumentNode.childIds(): List<List<Int>> {
    val lists = when (this) {
        is DocumentNode.Switcher -> variants
        is DocumentNode.Component -> slots.values.map { slot -> slot.nodes }
        else -> listOf(allChildren)
    }
    return lists.map { list -> list.map { child -> child.id } }
}

private fun DocumentNode.slotNames(): List<String> =
    if (this is DocumentNode.Component) slots.keys.toList() else emptyList()

/** The held components the patched document has not, also those whose id another kind of node took. */
private fun leftComponents(held: AppliedDocument, patched: PatchedDocument): Set<Int> {
    val left = patched.leftIds.filterTo(destination = HashSet()) { id -> id in held.componentsById }
    patched.changedNodes.forEach { [id, node] ->
        if (node !is DocumentNode.Component && id in held.componentsById) left.add(element = id)
    }
    return left
}

private fun askedIds(held: AppliedDocument, patched: PatchedDocument, leftComponentIds: Set<Int>): List<Int> {
    val kept = held.askedIds.filter { id -> id !in patched.changedNodes && id !in leftComponentIds }
    val asked = patched.changedNodes.values
        .filter { node -> node is DocumentNode.Component && !node.measured }
        .map { node -> node.id }
    return kept + asked
}

/** A node to work out again. It is [settled] when it is in the same component slot, or in none, as before. */
private class Visit(val node: DocumentNode, val slotParent: SlotParent?, val settled: Boolean)

/**
 * The slot parents and scroll indexes after a patch. Only the changed nodes, and the subtrees that may have another
 * slot parent than before, are visited.
 */
private class PlacedIndexes(private val held: AppliedDocument, private val patched: PatchedDocument) {
    val slotParents = HashMap(held.slotParents)
    val scrollIndexes = HashMap(held.scrollIndexes)
    private val pending = ArrayDeque<Visit>()

    fun update() {
        slotParents.keys.removeAll(patched.leftIds)
        scrollIndexes.keys.removeAll(patched.leftIds)
        pending.addLast(element = Visit(node = patched.indexed.document.root, slotParent = null, settled = true))
        while (pending.isNotEmpty()) {
            val visit = pending.removeLast()
            place(node = visit.node, slotParent = visit.slotParent)
            addChildren(visit = visit)
        }
    }

    private fun place(node: DocumentNode, slotParent: SlotParent?) {
        if (node is DocumentNode.Component && slotParent != null) {
            slotParents[node.id] = slotParent
        } else {
            slotParents.remove(key = node.id)
        }
        if (node is DocumentNode.Scroll && slotParent == null) {
            scrollIndexes[node.id] = held.reusableScrollIndex(node = node) ?: ScrollIndex.of(scroll = node)
        } else {
            scrollIndexes.remove(key = node.id)
        }
    }

    private fun addChildren(visit: Visit) {
        val node = visit.node
        val heldNode = held.nodesById[node.id]
        if (node is DocumentNode.Component) {
            node.slots.forEach { [name, slot] ->
                add(
                    children = slot.nodes,
                    slotParent = SlotParent(componentId = node.id, slotName = name),
                    stayed = (heldNode as? DocumentNode.Component)?.slots?.get(key = name)?.nodes,
                )
            }
        } else {
            val heldChildren = heldNode?.takeIf { visit.settled && it !is DocumentNode.Component }?.allChildren
            add(children = node.allChildren, slotParent = visit.slotParent, stayed = heldChildren)
        }
    }

    /** [stayed] are the held nodes whose slot parent is [slotParent] already. */
    private fun add(children: List<DocumentNode>, slotParent: SlotParent?, stayed: List<DocumentNode>?) {
        val stayedIds = stayed.orEmpty().mapTo(destination = HashSet()) { child -> child.id }
        children.forEach { child ->
            val settled = child.id in stayedIds
            if (!settled || child.id in patched.changedNodes) {
                pending.addLast(element = Visit(node = child, slotParent = slotParent, settled = settled))
            }
        }
    }
}

private fun switchersOf(held: AppliedDocument, patched: PatchedDocument, movesNodes: Boolean): SwitcherDescription? {
    val isStillDescribed = when (held.switchers) {
        null -> patched.changedNodes.values.none { node -> node is DocumentNode.Switcher }
        else -> !movesNodes && patched.changedNodes.values.all { node ->
            node.isDescribedAs(held = held.nodesById[node.id])
        }
    }
    if (isStillDescribed) return held.switchers
    val description = SwitcherDescription.of(root = patched.indexed.document.root)
    return description.takeIf { it.switcherIds.isNotEmpty() }
}

/** Whether a [SwitcherDescription] holds the same about this node as about [held]. */
private fun DocumentNode.isDescribedAs(held: DocumentNode?): Boolean = held != null &&
    x == held.x && y == held.y && width == held.width && height == held.height &&
    switcherKey() == held.switcherKey()

private fun DocumentNode.switcherKey(): SwitcherKey? = (this as? DocumentNode.Switcher)?.let { switcher ->
    SwitcherKey(id = switcher.id, selected = switcher.selected, variantCount = switcher.variants.size)
}
