package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** This node and every node under it, in scroll children, slots and every switcher variant, in no set order. */
internal fun DocumentNode.selfAndDescendants(): Sequence<DocumentNode> = sequence {
    val remaining = ArrayDeque<DocumentNode>()
    remaining.addLast(element = this@selfAndDescendants)
    while (remaining.isNotEmpty()) {
        val node = remaining.removeLast()
        yield(value = node)
        remaining.addAll(elements = node.childNodes())
    }
}

private fun DocumentNode.childNodes(): List<DocumentNode> = when (this) {
    is DocumentNode.Box -> children
    is DocumentNode.Scroll -> children
    is DocumentNode.Switcher -> variants.flatten()
    is DocumentNode.Component -> slots.values.flatMap { slot -> slot.nodes }
    is DocumentNode.Text -> emptyList()
}
