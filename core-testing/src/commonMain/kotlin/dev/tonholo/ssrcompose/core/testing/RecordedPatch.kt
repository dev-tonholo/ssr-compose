package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.Places
import dev.tonholo.ssrcompose.core.document.Splice

/** The patch that says what the edits did to the nodes that stayed, from [root] down. */
internal fun recordedPatch(root: EditableNode): DocumentPatch {
    val nodes = mutableListOf<DocumentNode>()
    val lists = mutableListOf<ChildListPatch>()
    val stayed = ArrayDeque(elements = listOf(root))
    while (stayed.isNotEmpty()) {
        val node = stayed.removeFirst()
        if (node.isChanged) nodes += node.own
        node.lists.forEach { [key, children] ->
            val kept = keptOf(parent = node.own.id, key = key, children = children)
            val splices = splicesOf(children = children, kept = kept, baseSize = node.baseSizes[key] ?: 0)
            val places = placesOf(children = children, kept = kept)
            if (splices.isNotEmpty() || places.isNotEmpty()) {
                lists += ChildListPatch(
                    parent = node.own.id,
                    slot = key.slot,
                    variant = key.variant,
                    splices = splices,
                    places = places,
                )
            }
            stayed.addAll(elements = children.filterIndexed { index, _ -> kept[index] != null })
        }
    }
    return DocumentPatch(nodes = nodes, lists = lists)
}

/** The base position of each child that stays in this list, in rising order, and null for each that is put in. */
private fun keptOf(parent: Int, key: ListKey, children: List<EditableNode>): List<Int?> {
    var next = 0
    return children.map { child ->
        val origin = child.origin
        val at = origin?.index?.takeIf { origin.parent == parent && origin.key == key && it >= next }
        if (at != null) next = at + 1
        at
    }
}

private fun splicesOf(children: List<EditableNode>, kept: List<Int?>, baseSize: Int): List<Splice> {
    val splices = mutableListOf<Splice>()
    val inserted = mutableListOf<DocumentNode>()
    var next = 0
    fun cutUpTo(end: Int) {
        if (end > next || inserted.isNotEmpty()) {
            splices += Splice(at = next, remove = end - next, insert = inserted.toList())
        }
        inserted.clear()
    }
    children.forEachIndexed { index, child ->
        val at = kept[index]
        if (at == null) {
            inserted += child.toDocumentNode()
        } else {
            cutUpTo(end = at)
            next = at + 1
        }
    }
    cutUpTo(end = baseSize)
    return splices
}

private fun placesOf(children: List<EditableNode>, kept: List<Int?>): List<Places> {
    val runs = mutableListOf<Places>()
    val run = mutableListOf<EditableNode>()
    fun close(end: Int) {
        if (run.isNotEmpty()) {
            runs += Places(
                from = end - run.size,
                x = run.takeIf { moved -> moved.any { it.isMovedAcross } }?.map { it.own.x },
                y = run.takeIf { moved -> moved.any { it.isMovedDown } }?.map { it.own.y },
            )
        }
        run.clear()
    }
    children.forEachIndexed { index, child ->
        val onlyMoved = kept[index] != null && !child.isChanged && (child.isMovedAcross || child.isMovedDown)
        if (onlyMoved) run += child else close(end = index)
    }
    close(end = children.size)
    return runs
}
