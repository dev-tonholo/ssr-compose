package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode

internal fun requireValidTree(root: DocumentNode) {
    val nodes = nodesOf(root = root)
    val ids = HashSet<Int>()
    nodes.forEach { node -> require(ids.add(node.id)) { "The id ${node.id} is repeated in the document" } }
    val switchers = nodes.filterIsInstance<DocumentNode.Switcher>().associateBy { switcher -> switcher.id }
    requireClickTargets(nodes = nodes, nodeOf = switchers::get)
}

/** Fails when a local click of [nodes] names a switcher or a variant that [nodeOf] does not give. */
internal fun requireClickTargets(nodes: Iterable<DocumentNode>, nodeOf: (Int) -> DocumentNode?) {
    nodes.forEach { node ->
        val click = node.click as? Click.Local ?: return@forEach
        val variants = (nodeOf(click.switcher) as? DocumentNode.Switcher)?.variants.orEmpty()
        require(click.variant in variants.indices) {
            "A local click names variant ${click.variant} of switcher ${click.switcher}, which the document lacks"
        }
    }
}

private fun nodesOf(root: DocumentNode): List<DocumentNode> {
    val found = mutableListOf<DocumentNode>()
    val pending = ArrayDeque<DocumentNode>()
    pending.addLast(element = root)
    while (pending.isNotEmpty()) {
        val node = pending.removeLast()
        found += node
        node.forEachChild { child -> pending.addLast(element = child) }
    }
    return found
}

private val DocumentNode.click: Click?
    get() = when (this) {
        is DocumentNode.Box -> click
        is DocumentNode.Text -> click
        is DocumentNode.Scroll, is DocumentNode.Switcher, is DocumentNode.Component -> null
    }

internal inline fun DocumentNode.forEachChild(action: (DocumentNode) -> Unit) {
    when (this) {
        is DocumentNode.Box -> children.forEach(action)
        is DocumentNode.Scroll -> children.forEach(action)
        is DocumentNode.Switcher -> variants.forEach { variant -> variant.forEach(action) }
        is DocumentNode.Component -> slots.values.forEach { slot -> slot.nodes.forEach(action) }
        is DocumentNode.Text -> Unit
    }
}
