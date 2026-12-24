package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.random.Random

private const val MAX_SLOTS = 5
private const val MIN_VARIANTS = 2
private const val MAX_VARIANTS = 16
private const val MAX_NEW_NODES = 3
private const val NEW_NODE_DEPTH = 3

/** Edits of which child lists a component or a switcher has, and of the order of its slots. */
internal class ShapeEdits(private val random: Random, private val nodes: RandomNodes) : RandomEditGroup {
    private var slotsAdded = 0

    override val all: List<RandomEdit> = listOf(::swapSlots, ::addSlot, ::removeSlot, ::addVariant, ::removeVariant)

    private fun swapSlots(root: EditableNode): Boolean {
        val node = componentWith(root = root) { it.slots.size > 1 }
        val component = node?.own as? DocumentNode.Component ?: return false
        val names = component.slots.keys.toMutableList()
        val [first, second] = names.indices.shuffled(random = random)
        names[first] = names[second].also { names[second] = names[first] }
        node.change(fields = component.copy(slots = names.associateWith { component.slots.getValue(key = it) }))
        return true
    }

    private fun addSlot(root: EditableNode): Boolean {
        val node = componentWith(root = root) { it.slots.size < MAX_SLOTS }
        val component = node?.own as? DocumentNode.Component ?: return false
        val name = "added-${component.id}-${slotsAdded++}"
        node.lists[ListKey(slot = name)] = newNodes()
        node.change(fields = component.copy(slots = component.slots + (name to emptySlotContent())))
        return true
    }

    private fun removeSlot(root: EditableNode): Boolean {
        val node = componentWith(root = root) { it.slots.isNotEmpty() }
        val component = node?.own as? DocumentNode.Component ?: return false
        val name = component.slots.keys.random(random = random)
        node.lists.remove(key = ListKey(slot = name))
        node.change(fields = component.copy(slots = component.slots - name))
        return true
    }

    private fun addVariant(root: EditableNode): Boolean {
        val node = switcherWith(root = root) { it.variants.size < MAX_VARIANTS }
        val switcher = node?.own as? DocumentNode.Switcher ?: return false
        val variants = variantsOf(node = node, switcher = switcher)
        variants.add(index = random.nextInt(until = variants.size + 1), element = newNodes())
        setVariants(node = node, switcher = switcher, variants = variants)
        return true
    }

    private fun removeVariant(root: EditableNode): Boolean {
        val node = switcherWith(root = root) { it.variants.size > MIN_VARIANTS }
        val switcher = node?.own as? DocumentNode.Switcher ?: return false
        val variants = variantsOf(node = node, switcher = switcher)
        variants.removeAt(index = random.nextInt(until = variants.size))
        setVariants(node = node, switcher = switcher, variants = variants)
        return true
    }

    private fun variantsOf(node: EditableNode, switcher: DocumentNode.Switcher) =
        switcher.variants.indices.mapTo(destination = mutableListOf()) { index ->
            node.lists.getValue(key = ListKey(variant = index))
        }

    private fun setVariants(
        node: EditableNode,
        switcher: DocumentNode.Switcher,
        variants: List<MutableList<EditableNode>>,
    ) {
        switcher.variants.indices.forEach { node.lists.remove(key = ListKey(variant = it)) }
        variants.forEachIndexed { index, list -> node.lists[ListKey(variant = index)] = list }
        val selected = switcher.selected.coerceAtMost(maximumValue = variants.lastIndex)
        node.change(fields = switcher.copy(selected = selected, variants = variants.map { emptyList() }))
    }

    private fun newNodes(): MutableList<EditableNode> =
        MutableList(size = random.nextInt(until = MAX_NEW_NODES)) {
            EditableNode.new(node = nodes.node(depth = NEW_NODE_DEPTH))
        }

    private fun componentWith(root: EditableNode, matches: (DocumentNode.Component) -> Boolean): EditableNode? =
        root.subtree()
            .filter { node -> (node.own as? DocumentNode.Component)?.let(matches) == true }
            .randomOrNull(random = random)

    private fun switcherWith(root: EditableNode, matches: (DocumentNode.Switcher) -> Boolean): EditableNode? =
        root.subtree()
            .filter { node -> (node.own as? DocumentNode.Switcher)?.let(matches) == true }
            .randomOrNull(random = random)
}
