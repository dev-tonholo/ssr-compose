package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.random.Random

private const val NEW_NODE_DEPTH = 2

/** Edits of which nodes a child list holds, in what order and where. */
internal class ListEdits(private val random: Random, private val nodes: RandomNodes) : RandomEditGroup {
    override val all: List<RandomEdit> =
        listOf(::insertNode, ::removeNode, ::replaceNode, ::moveInList, ::moveToAnotherList, ::moveRows)

    private fun insertNode(root: EditableNode): Boolean {
        val list = listsUnder(root = root).randomOrNull(random = random) ?: return false
        val added = EditableNode.new(node = nodes.node(depth = NEW_NODE_DEPTH))
        list.add(index = random.nextInt(until = list.size + 1), element = added)
        return true
    }

    private fun removeNode(root: EditableNode): Boolean {
        val list = filledList(root = root) ?: return false
        list.removeAt(index = random.nextInt(until = list.size))
        return true
    }

    private fun replaceNode(root: EditableNode): Boolean {
        val list = filledList(root = root) ?: return false
        val index = random.nextInt(until = list.size)
        list[index] = EditableNode.new(node = nodes.otherKind(old = list[index].own))
        return true
    }

    private fun moveInList(root: EditableNode): Boolean {
        val list = listsUnder(root = root).filter { it.size > 1 }.randomOrNull(random = random) ?: return false
        val moved = list.removeAt(index = random.nextInt(until = list.size))
        list.add(index = random.nextInt(until = list.size + 1), element = moved)
        return true
    }

    private fun moveToAnotherList(root: EditableNode): Boolean {
        val source = filledList(root = root) ?: return false
        val moved = source.random(random = random)
        val inside = moved.subtree().flatMap { it.lists.values }
        val target = listsUnder(root = root)
            .filter { list -> list !== source && inside.none { it === list } }
            .randomOrNull(random = random)
        if (target != null) {
            source.removeAt(index = source.indexOfFirst { it === moved })
            target.add(index = random.nextInt(until = target.size + 1), element = moved)
        }
        return target != null
    }

    private fun moveRows(root: EditableNode): Boolean {
        val list = filledList(root = root) ?: return false
        val from = random.nextInt(until = list.size)
        val isDown = random.nextBoolean()
        list.subList(fromIndex = from, toIndex = list.size).forEach { row -> shift(row = row, isDown = isDown) }
        return true
    }

    private fun shift(row: EditableNode, isDown: Boolean) {
        val across = if (isDown) 0f else 1f + random.coordinate()
        val down = if (isDown) 1f + random.coordinate() else 0f
        row.own = moved(node = row.own, x = row.own.x + across, y = row.own.y + down)
        if (isDown) row.isMovedDown = true else row.isMovedAcross = true
    }

    private fun moved(node: DocumentNode, x: Float, y: Float): DocumentNode = when (node) {
        is DocumentNode.Box -> node.copy(x = x, y = y)
        is DocumentNode.Text -> node.copy(x = x, y = y)
        is DocumentNode.Scroll -> node.copy(x = x, y = y)
        is DocumentNode.Switcher -> node.copy(x = x, y = y)
        is DocumentNode.Component -> node.copy(x = x, y = y)
    }

    private fun listsUnder(root: EditableNode): List<MutableList<EditableNode>> =
        root.subtree().flatMap { node -> node.lists.values }

    private fun filledList(root: EditableNode): MutableList<EditableNode>? =
        listsUnder(root = root).filter { it.isNotEmpty() }.randomOrNull(random = random)
}
