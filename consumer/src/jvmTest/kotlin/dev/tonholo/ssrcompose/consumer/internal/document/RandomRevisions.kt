package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.random.Random

private const val KINDS = 8
private const val INSERT = 0
private const val REMOVE = 1
private const val SWAP = 2
private const val EDITED_ONE_IN = 8
private const val EDITS = 3
private const val TEXT_EDIT = 0
private const val SIZE_EDIT = 1
private const val MISSED_ONE_IN = 3
private const val FEWEST_ROWS = 2

/** Scrolls of texts that start at [rows] rows, each one a random change of the one before. */
internal class RandomRevisions(private val random: Random, rows: Int) {
    private val nodes = textNodes(count = rows).map { it as DocumentNode.Text }.toMutableList()
    private var nextRow = rows
    private var changes = 0

    fun next(): ScreenDocument {
        changes += 1
        when (random.nextInt(until = KINDS)) {
            INSERT -> nodes.add(index = random.nextInt(until = nodes.size + 1), element = newRow())
            REMOVE -> if (nodes.size > FEWEST_ROWS) nodes.removeAt(index = random.nextInt(until = nodes.size))
            SWAP -> swap()
            else -> edit()
        }
        return scrollOf(
            children = nodes.toList(),
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            content = nodes.size * TEXT_ROW_SIDE,
        )
    }

    fun isMissed(): Boolean = random.nextInt(until = MISSED_ONE_IN) == 0

    private fun newRow() = textNode(index = nextRow++, y = nodes.size * TEXT_ROW_SIDE)

    private fun swap() {
        val from = random.nextInt(until = nodes.size)
        val to = random.nextInt(until = nodes.size)
        nodes[from] = nodes[to].also { nodes[to] = nodes[from] }
    }

    private fun edit() {
        for (position in nodes.indices) {
            if (random.nextInt(until = EDITED_ONE_IN) != 0) continue
            val node = nodes[position]
            nodes[position] = when (random.nextInt(until = EDITS)) {
                TEXT_EDIT -> node.copy(text = "text $changes")
                SIZE_EDIT -> node.copy(height = TEXT_ROW_SIDE + changes)
                else -> node.copy(x = changes.toFloat())
            }
        }
    }
}
