package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Which child list of a node: its children when both are null, else a slot or a variant.
 *
 * A sender chooses slot names and variants, so it can give many keys one hash. The order lets a hash map search those
 * keys as a tree in place of one after the other.
 */
internal data class ChildListKey(val slot: String? = null, val variant: Int? = null) : Comparable<ChildListKey> {
    override fun compareTo(other: ChildListKey): Int = compareValuesBy(a = this, b = other, { it.slot }, { it.variant })
}

internal fun DocumentNode.childListKeys(): List<ChildListKey> = when (this) {
    is DocumentNode.Text -> emptyList()
    is DocumentNode.Box, is DocumentNode.Scroll -> listOf(ChildListKey())
    is DocumentNode.Switcher -> variants.indices.map { ChildListKey(variant = it) }
    is DocumentNode.Component -> slots.keys.map { ChildListKey(slot = it) }
}

/** The child list [key] names, or null when the node does not have it. */
internal fun DocumentNode.childList(key: ChildListKey): List<DocumentNode>? = when (this) {
    is DocumentNode.Text -> null
    is DocumentNode.Box -> children.takeIf { key == ChildListKey() }
    is DocumentNode.Scroll -> children.takeIf { key == ChildListKey() }
    is DocumentNode.Switcher -> key.variant?.takeIf { key.slot == null }?.let { variants.getOrNull(index = it) }
    is DocumentNode.Component -> key.slot?.takeIf { key.variant == null }?.let { slots[it]?.nodes }
}

/**
 * This node with each child list replaced by what [transform] gives for it, or this node itself when every list is the
 * one it already has. Slots keep their order.
 */
internal fun DocumentNode.withChildLists(transform: (ChildListKey) -> List<DocumentNode>): DocumentNode {
    val lists = childListKeys().associateWith(valueSelector = transform)
    return if (lists.all { [key, list] -> list === childList(key = key) }) this else replacingLists(lists = lists)
}

private fun DocumentNode.replacingLists(lists: Map<ChildListKey, List<DocumentNode>>): DocumentNode = when (this) {
    is DocumentNode.Text -> this
    is DocumentNode.Box -> copy(children = lists.getValue(key = ChildListKey()))
    is DocumentNode.Scroll -> copy(children = lists.getValue(key = ChildListKey()))
    is DocumentNode.Switcher ->
        copy(variants = variants.indices.map { lists.getValue(key = ChildListKey(variant = it)) })
    is DocumentNode.Component -> copy(
        slots = slots.mapValues { [name, slot] ->
            val nodes = lists.getValue(key = ChildListKey(slot = name))
            if (nodes === slot.nodes) slot else slot.copy(nodes = nodes)
        },
    )
}
