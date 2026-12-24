package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** The components on the draw path under [root], mapped to their pre-order draw index. */
internal fun drawOrderOf(root: DocumentNode): Map<Int, Int> {
    val order = LinkedHashMap<Int, Int>()
    val pending = ArrayDeque(elements = listOf(root))
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        if (node is DocumentNode.Component) order[node.id] = order.size
        pending.addAll(elements = node.drawnChildren.asReversed())
    }
    return order
}

private val DocumentNode.drawnChildren: List<DocumentNode>
    get() = if (this is DocumentNode.Switcher) variants[selected] else allChildren
