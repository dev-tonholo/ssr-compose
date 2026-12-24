package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Every node the patch takes out: cut by a splice, or in a slot or variant a node of the patch no longer has. */
internal fun removedNodes(targets: PatchTargets): Map<Int, DocumentNode> {
    val removed = HashMap<Int, DocumentNode>()
    val pending = ArrayDeque<DocumentNode>()
    targets.entries.forEach { [id, entry] ->
        val base = targets.base(id = id)
        base.childListKeys().filter { entry.childList(key = it) == null }.forEach { key ->
            pending.addAll(elements = base.childList(key = key).orEmpty())
        }
    }
    targets.lists.forEach { [parent, byKey] ->
        val base = targets.base(id = parent)
        byKey.forEach { [key, list] ->
            val children = base.childList(key = key).orEmpty()
            list.splices.forEach { splice ->
                val end = splice.at.toLong() + splice.remove
                fitsOnlyIf(condition = end <= children.size) {
                    "A splice of the node $parent ends past its list, at $end"
                }
                for (index in splice.at until end.toInt()) pending.addLast(element = children[index])
            }
        }
    }
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        removed[node.id] = node
        node.forEachChild { child -> pending.addLast(element = child) }
    }
    return removed
}
