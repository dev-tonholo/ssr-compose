package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.NodeSemantics

// Levels are counted as the codec counts them. A node's own map is the first level of the node, and what the codec
// leaves out, such as an empty map of values, takes none.

/** The level of the root box in a whole `Screen`: the message and its document are around it. */
internal const val ROOT_LEVEL = 3

private const val NODE_LEVEL = 1
private const val FIELD_MAP_LEVEL = 2
private const val NESTED_FIELD_MAP_LEVEL = 3
private const val VARIANT_LIST_LEVEL = 3
private const val SLOT_LIST_LEVEL = 4
private const val VALUE_LEVEL = 3
private const val LEVELS_TO_A_LIST_ITEM = 2

/** How many levels below its parent's map the map of a child is. */
internal fun childLevelOffset(parent: DocumentNode): Int = when (parent) {
    is DocumentNode.Text -> 0
    is DocumentNode.Box, is DocumentNode.Scroll -> FIELD_MAP_LEVEL
    is DocumentNode.Switcher -> VARIANT_LIST_LEVEL
    is DocumentNode.Component -> SLOT_LIST_LEVEL
}

/** The levels [node] takes without its children. */
internal fun ownLevels(node: DocumentNode): Int = when (node) {
    is DocumentNode.Box ->
        maxOf(
            a = decorationLevels(decoration = node.decoration),
            b = clickLevels(click = node.click),
            c = semanticsLevels(semantics = node.semantics),
        )
    is DocumentNode.Text -> maxOf(
        a = FIELD_MAP_LEVEL,
        b = clickLevels(click = node.click),
        c = semanticsLevels(semantics = node.semantics),
    )
    is DocumentNode.Scroll -> NODE_LEVEL
    is DocumentNode.Switcher -> VARIANT_LIST_LEVEL
    is DocumentNode.Component -> maxOf(
        a = valueLevels(values = node.values.values),
        b = if (node.callbacks.isEmpty()) NODE_LEVEL else FIELD_MAP_LEVEL,
        c = if (node.slots.isEmpty()) NODE_LEVEL else SLOT_LIST_LEVEL,
    )
}

private fun decorationLevels(decoration: Decoration?): Int = when {
    decoration == null -> NODE_LEVEL
    decoration.border != null || decoration.shape != Decoration.Shape.Rectangle -> NESTED_FIELD_MAP_LEVEL
    else -> FIELD_MAP_LEVEL
}

private fun clickLevels(click: Click?): Int = if (click == null) NODE_LEVEL else FIELD_MAP_LEVEL

private fun semanticsLevels(semantics: NodeSemantics?): Int = if (semantics == null) NODE_LEVEL else FIELD_MAP_LEVEL

private fun valueLevels(values: Collection<DataValue>): Int {
    var deepest = NODE_LEVEL
    val pending = ArrayDeque(elements = values.map { value -> value to VALUE_LEVEL })
    while (pending.isNotEmpty()) {
        val [value, level] = pending.removeLast()
        if (value is DataValue.ListValue) {
            deepest = maxOf(a = deepest, b = level + 1)
            value.items.forEach { pending.addLast(element = it to level + LEVELS_TO_A_LIST_ITEM) }
        } else {
            deepest = maxOf(a = deepest, b = level)
        }
    }
    return deepest
}
