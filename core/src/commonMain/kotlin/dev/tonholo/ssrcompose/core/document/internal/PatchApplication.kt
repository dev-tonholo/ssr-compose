package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch

/** The parts of a patched document, checked against the document rules. */
internal class PatchOutcome(
    val root: DocumentNode.Box,
    val nodesById: Map<Int, DocumentNode>,
    val parentsById: Map<Int, Int>,
    val changedNodes: Map<Int, DocumentNode>,
    val leftIds: Set<Int>,
    val changesOrder: Boolean,
)

/**
 * Puts a patch on a document given by its [nodes] and [parents] by id. It visits the changed, removed and inserted
 * nodes, their parents, and the children of each changed list. The two maps are copied once.
 */
internal class PatchApplication(
    private val nodes: Map<Int, DocumentNode>,
    private val parents: Map<Int, Int>,
    private val rootId: Int,
) {
    fun apply(patch: DocumentPatch): PatchOutcome {
        val targets = PatchTargets(nodes = nodes, patch = patch)
        val removed = removedNodes(targets = targets)
        targets.changedIds().forEach { id ->
            fitsOnlyIf(condition = id !in removed) { "The patch changes the node $id and removes it" }
        }
        val dirty = dirtyTree(targets = targets, parents = parents, rootId = rootId)
        val inserted = insertedNodes(targets = targets, removed = removed, dirty = dirty)
        val updated = rebuilt(targets = targets, dirty = dirty, inserted = inserted)
        val nodesById = HashMap(nodes).apply {
            keys.removeAll(elements = removed.keys)
            putAll(from = inserted.nodes)
            putAll(from = updated)
        }
        val parentsById = HashMap(parents).apply {
            keys.removeAll(elements = removed.keys)
            putAll(from = inserted.parents)
        }
        requireClicks(targets = targets, removed = removed, inserted = inserted, result = nodesById)
        return PatchOutcome(
            root = nodesById.getValue(key = rootId) as DocumentNode.Box,
            nodesById = nodesById,
            parentsById = parentsById,
            changedNodes = inserted.nodes.filter { [id, node] -> nodes[id] !== node } + updated,
            leftIds = removed.keys - inserted.nodes.keys,
            changesOrder = changesOrder(targets = targets, removed = removed, inserted = inserted),
        )
    }

    private fun insertedNodes(
        targets: PatchTargets,
        removed: Map<Int, DocumentNode>,
        dirty: DirtyTree,
    ): InsertedNodes {
        val inserted = InsertedNodes(base = nodes, removed = removed)
        targets.entries.values.forEach { entry ->
            requireRoom(node = entry, level = dirty.levels.getValue(key = entry.id))
        }
        targets.lists.forEach { [parent, byKey] ->
            val level = dirty.levels.getValue(key = parent) + childLevelOffset(parent = targets.after(id = parent))
            byKey.values.flatMap { it.splices }.flatMap { it.insert }.forEach { root ->
                inserted.add(root = root, parent = parent, level = level)
            }
        }
        return inserted
    }

    /** The new object of each node that is no longer the one of the base, built from the leaves up. */
    private fun rebuilt(targets: PatchTargets, dirty: DirtyTree, inserted: InsertedNodes): Map<Int, DocumentNode> {
        val updated = HashMap<Int, DocumentNode>()
        val lists = RebuiltLists(updated = updated, inserted = inserted)
        dirty.topDown.asReversed().forEach { id ->
            val base = targets.base(id = id)
            val node = keepingRules {
                targets.after(id = id).withChildLists { key ->
                    val held = base.childList(key = key).orEmpty()
                    val patch = targets.lists[id]?.get(key = key)
                    val isUntouched = patch == null &&
                        (id !in dirty.parentsOfDirty || held.none { child -> child.id in updated })
                    if (isUntouched) held else lists.list(base = held, patch = patch)
                }
            }
            if (node !== base) updated[id] = node
        }
        return updated
    }

    private fun requireClicks(
        targets: PatchTargets,
        removed: Map<Int, DocumentNode>,
        inserted: InsertedNodes,
        result: Map<Int, DocumentNode>,
    ) {
        val lostVariants = removed.values.any { it is DocumentNode.Switcher } ||
            targets.entries.values.any { entry ->
                entry is DocumentNode.Switcher && entry.variants.size < variantCount(id = entry.id)
            }
        val checked = if (lostVariants) result.values else targets.entries.values + inserted.nodes.values
        keepingRules { requireClickTargets(nodes = checked, nodeOf = result::get) }
    }

    private fun variantCount(id: Int): Int = (nodes[id] as? DocumentNode.Switcher)?.variants?.size ?: 0

    private fun changesOrder(targets: PatchTargets, removed: Map<Int, DocumentNode>, inserted: InsertedNodes): Boolean =
        removed.values.any { it is DocumentNode.Component } ||
            inserted.nodes.values.any { it is DocumentNode.Component } ||
            targets.entries.values.any { entry -> reorders(base = targets.base(id = entry.id), entry = entry) }

    private fun reorders(base: DocumentNode, entry: DocumentNode): Boolean = when (entry) {
        is DocumentNode.Switcher if base is DocumentNode.Switcher ->
            entry.selected != base.selected || entry.variants.size != base.variants.size
        is DocumentNode.Component if base is DocumentNode.Component ->
            entry.slots.keys.toList() != base.slots.keys.toList()
        else -> false
    }
}
