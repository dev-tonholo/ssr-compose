package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.ChildListPatch
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Places

/**
 * Builds the child lists of a result from those of the base. [updated] holds the new object of each node that changed,
 * and gets one for each node a run of places moves.
 */
internal class RebuiltLists(
    private val updated: MutableMap<Int, DocumentNode>,
    private val inserted: InsertedNodes,
) {
    /** The list after [patch], copied once at most, or [base] itself when every child stays the same object. */
    fun list(base: List<DocumentNode>, patch: ChildListPatch?): List<DocumentNode> {
        val result = spliced(base = base, patch = patch)
        patch?.places?.forEach { run -> move(list = result, run = run) }
        return if (isSame(first = base, second = result)) base else result
    }

    private fun spliced(base: List<DocumentNode>, patch: ChildListPatch?): MutableList<DocumentNode> {
        val result = ArrayList<DocumentNode>(base.size)
        var next = 0
        fun keepUpTo(end: Int) {
            while (next < end) {
                val held = base[next++]
                result.add(element = updated[held.id] ?: held)
            }
        }
        patch?.splices?.forEach { splice ->
            keepUpTo(end = splice.at)
            next += splice.remove
            splice.insert.forEach { result.add(element = inserted.chosen(inserted = it)) }
        }
        keepUpTo(end = base.size)
        return result
    }

    private fun move(list: MutableList<DocumentNode>, run: Places) {
        val count = (run.x ?: run.y).orEmpty().size
        val end = run.from.toLong() + count
        fitsOnlyIf(end <= list.size) { "A run of places ends past its list, at $end" }
        repeat(times = count) { offset ->
            val index = run.from + offset
            val node = list[index]
            val x = run.x?.get(index = offset) ?: node.x
            val y = run.y?.get(index = offset) ?: node.y
            if (x != node.x || y != node.y) {
                val moved = keepingRules { node.placedAt(x = x, y = y) }
                list[index] = moved
                updated[moved.id] = moved
            }
        }
    }

    private fun isSame(first: List<DocumentNode>, second: List<DocumentNode>): Boolean {
        if (first.size != second.size) return false
        val others = second.iterator()
        return first.all { node -> node === others.next() }
    }
}

private fun DocumentNode.placedAt(x: Float, y: Float): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(x = x, y = y)
    is DocumentNode.Text -> copy(x = x, y = y)
    is DocumentNode.Scroll -> copy(x = x, y = y)
    is DocumentNode.Switcher -> copy(x = x, y = y)
    is DocumentNode.Component -> copy(x = x, y = y)
}
