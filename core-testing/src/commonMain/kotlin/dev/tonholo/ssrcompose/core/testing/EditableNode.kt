package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Which child list of a node: its children when both are null. */
internal data class ListKey(val slot: String? = null, val variant: Int? = null)

/** Where the base has a node. */
internal data class Origin(val parent: Int, val key: ListKey, val index: Int)

/**
 * A node while it is edited: [own] are its fields, with every child list empty, and [lists] its child lists.
 * [origin] is null for the root and for a node the base does not have.
 */
internal class EditableNode private constructor(
    var own: DocumentNode,
    val lists: MutableMap<ListKey, MutableList<EditableNode>>,
    val origin: Origin?,
) {
    val baseSizes: Map<ListKey, Int> = lists.mapValues { [_, children] -> children.size }
    var isChanged = false
    var isMovedAcross = false
    var isMovedDown = false

    fun subtree(): List<EditableNode> =
        listOf(this) + lists.values.flatten().flatMap { child -> child.subtree() }

    fun change(fields: DocumentNode) {
        own = fields
        isChanged = true
    }

    fun toDocumentNode(): DocumentNode {
        fun list(key: ListKey) = lists.getValue(key = key).map { child -> child.toDocumentNode() }
        return when (val node = own) {
            is DocumentNode.Text -> node
            is DocumentNode.Box -> node.copy(children = list(key = ListKey()))
            is DocumentNode.Scroll -> node.copy(children = list(key = ListKey()))
            is DocumentNode.Switcher ->
                node.copy(variants = node.variants.indices.map { list(key = ListKey(variant = it)) })
            is DocumentNode.Component -> node.copy(
                slots = node.slots.mapValues { [name, slot] -> slot.copy(nodes = list(key = ListKey(slot = name))) },
            )
        }
    }

    companion object {
        fun of(node: DocumentNode, origin: Origin?, isFromBase: Boolean): EditableNode {
            val lists = childListsOf(node = node).mapValues { [key, children] ->
                children.mapIndexedTo(destination = mutableListOf()) { index, child ->
                    val childOrigin = Origin(parent = node.id, key = key, index = index).takeIf { isFromBase }
                    of(node = child, origin = childOrigin, isFromBase = isFromBase)
                }
            }
            return EditableNode(own = withoutChildren(node = node), lists = LinkedHashMap(lists), origin = origin)
        }

        fun new(node: DocumentNode): EditableNode = of(node = node, origin = null, isFromBase = false)
    }
}

private fun childListsOf(node: DocumentNode): Map<ListKey, List<DocumentNode>> = when (node) {
    is DocumentNode.Text -> emptyMap()
    is DocumentNode.Box -> mapOf(ListKey() to node.children)
    is DocumentNode.Scroll -> mapOf(ListKey() to node.children)
    is DocumentNode.Switcher ->
        node.variants.indices.associate { ListKey(variant = it) to node.variants[it] }
    is DocumentNode.Component ->
        node.slots.entries.associate { [name, slot] -> ListKey(slot = name) to slot.nodes }
}

private fun withoutChildren(node: DocumentNode): DocumentNode = when (node) {
    is DocumentNode.Text -> node
    is DocumentNode.Box -> node.copy(children = emptyList())
    is DocumentNode.Scroll -> node.copy(children = emptyList())
    is DocumentNode.Switcher -> node.copy(variants = node.variants.map { emptyList() })
    is DocumentNode.Component ->
        node.copy(slots = node.slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) })
}
