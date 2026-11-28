package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** This node and the nodes [childrenOf] leads to from it, each before its children, in the order they are listed. */
internal fun DocumentNode.depthFirst(childrenOf: (DocumentNode) -> List<DocumentNode>): Sequence<DocumentNode> {
    val start = this
    return sequence {
        val pending = ArrayDeque(elements = listOf(start))
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            yield(value = node)
            pending.addAll(elements = childrenOf(node).asReversed())
        }
    }
}
