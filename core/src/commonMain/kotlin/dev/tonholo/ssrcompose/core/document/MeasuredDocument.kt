package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.forEachChild

/**
 * Returns a copy of this document where every [DocumentNode.Component] has [DocumentNode.Component.measured] set to
 * true, sharing every unchanged node, child list, and slot content by reference.
 */
@InternalSsrComposeApi
public fun ScreenDocument.withEveryComponentMeasured(): ScreenDocument {
    val postOrder = collectPostOrder(root = root)
    val updated = HashMap<Int, DocumentNode>(postOrder.size)
    for (node in postOrder) {
        updated[node.id] = node.withMeasuredChildren(updated = updated)
    }
    val updatedRoot = updated.getValue(key = root.id) as DocumentNode.Box
    return if (updatedRoot === root) this else ScreenDocument(root = updatedRoot)
}

private fun collectPostOrder(root: DocumentNode): List<DocumentNode> {
    val stack = ArrayDeque<DocumentNode>()
    val reversePostOrder = ArrayDeque<DocumentNode>()
    stack.addLast(element = root)
    while (stack.isNotEmpty()) {
        val node = stack.removeLast()
        reversePostOrder.addLast(element = node)
        node.forEachChild { child -> stack.addLast(element = child) }
    }
    return reversePostOrder.reversed()
}

private fun DocumentNode.withMeasuredChildren(updated: Map<Int, DocumentNode>): DocumentNode = when (this) {
    is DocumentNode.Text -> this
    is DocumentNode.Box -> withReconciledChildren(updated = updated)
    is DocumentNode.Scroll -> withReconciledChildren(updated = updated)
    is DocumentNode.Switcher -> withReconciledVariants(updated = updated)
    is DocumentNode.Component -> withMeasuredSlots(updated = updated)
}

private fun DocumentNode.Box.withReconciledChildren(updated: Map<Int, DocumentNode>): DocumentNode.Box {
    val nextChildren = reconcileNodeList(nodes = children, updated = updated)
    return if (nextChildren === children) this else copy(children = nextChildren)
}

private fun DocumentNode.Scroll.withReconciledChildren(updated: Map<Int, DocumentNode>): DocumentNode.Scroll {
    val nextChildren = reconcileNodeList(nodes = children, updated = updated)
    return if (nextChildren === children) this else copy(children = nextChildren)
}

private fun DocumentNode.Switcher.withReconciledVariants(updated: Map<Int, DocumentNode>): DocumentNode.Switcher {
    val nextVariants = reconcileVariants(variants = variants, updated = updated)
    return if (nextVariants === variants) this else copy(variants = nextVariants)
}

private fun DocumentNode.Component.withMeasuredSlots(updated: Map<Int, DocumentNode>): DocumentNode.Component {
    val nextSlots = reconcileSlots(slots = slots, updated = updated)
    return if (measured && nextSlots === slots) this else copy(slots = nextSlots, measured = true)
}

private fun reconcileNodeList(nodes: List<DocumentNode>, updated: Map<Int, DocumentNode>): List<DocumentNode> {
    var changed = false
    val result = ArrayList<DocumentNode>(nodes.size)
    for (node in nodes) {
        val next = updated.getValue(key = node.id)
        if (next !== node) changed = true
        result.add(element = next)
    }
    return if (changed) result else nodes
}

private fun reconcileVariants(
    variants: List<List<DocumentNode>>,
    updated: Map<Int, DocumentNode>,
): List<List<DocumentNode>> {
    var changed = false
    val result = ArrayList<List<DocumentNode>>(variants.size)
    for (variant in variants) {
        val nextVariant = reconcileNodeList(nodes = variant, updated = updated)
        if (nextVariant !== variant) changed = true
        result.add(element = nextVariant)
    }
    return if (changed) result else variants
}

private fun reconcileSlots(
    slots: Map<String, SlotContent>,
    updated: Map<Int, DocumentNode>,
): Map<String, SlotContent> {
    var changed = false
    val result = LinkedHashMap<String, SlotContent>(slots.size)
    for ([name, slot] in slots) {
        val nextNodes = reconcileNodeList(nodes = slot.nodes, updated = updated)
        val nextSlot = if (nextNodes === slot.nodes) {
            slot
        } else {
            changed = true
            slot.copy(nodes = nextNodes)
        }
        result[name] = nextSlot
    }
    return if (changed) result else slots
}
