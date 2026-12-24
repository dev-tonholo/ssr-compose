package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch

/** What a patch changes in the base [nodes]: every node and child list it names is there. */
internal class PatchTargets(private val nodes: Map<Int, DocumentNode>, patch: DocumentPatch) {
    val entries: Map<Int, DocumentNode> = patch.nodes.associateBy { entry -> entry.id }

    val lists: Map<Int, Map<ChildListKey, ChildListPatch>> = patch.lists
        .groupBy { list -> list.parent }
        .mapValues { [_, lists] -> lists.associateBy { ChildListKey(slot = it.slot, variant = it.variant) } }

    init {
        entries.values.forEach { entry ->
            fitsOnlyIf(condition = entry::class == base(id = entry.id)::class) {
                "The node ${entry.id} has another kind"
            }
        }
        lists.forEach { [parent, byKey] ->
            val node = after(id = parent)
            byKey.keys.forEach { key ->
                fitsOnlyIf(condition = node.childList(key = key) != null) { "The node $parent has no child list $key" }
            }
        }
    }

    fun base(id: Int): DocumentNode {
        val node = nodes[id]
        fitsOnlyIf(condition = node != null) { "The node $id is not in the base" }
        return requireNotNull(value = node)
    }

    /** The node with the fields it has after the patch. Its child lists are not yet those of the result. */
    fun after(id: Int): DocumentNode = entries[id] ?: base(id = id)

    fun changedIds(): Set<Int> = entries.keys + lists.keys
}
