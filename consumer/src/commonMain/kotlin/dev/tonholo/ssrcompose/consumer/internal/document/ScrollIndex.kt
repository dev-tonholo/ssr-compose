package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Finds the children of one [DocumentNode.Scroll] by where they are along the scroll axis, in dp.
 * The reconciler builds it off the main thread, so that placing the children near the viewport skips most of the
 * others, in whatever order the document lists them.
 *
 * It is an interval tree in arrays. The children are ordered by [starts], and the middle of each range holds the
 * latest end of that range in [latestEnds].
 */
internal class ScrollIndex private constructor(
    private val children: IntArray,
    private val starts: FloatArray,
    private val ends: FloatArray,
    private val latestEnds: FloatArray,
) {
    /** The children that end after [start] and start before [end], in document order. */
    fun childrenBetween(start: Float, end: Float): IntArray {
        val found = FoundChildren()
        fun search(low: Int, high: Int) {
            val middle = middleOf(low = low, high = high)
            if (low == high || latestEnds[middle] <= start) return
            search(low = low, high = middle)
            if (starts[middle] >= end) return
            if (ends[middle] > start) found.add(child = children[middle])
            search(low = middle + 1, high = high)
        }
        search(low = 0, high = children.size)
        return found.inDocumentOrder()
    }

    /** Whether every child of [scroll] is where this index has it, whatever else changed in it. */
    fun matches(scroll: DocumentNode.Scroll): Boolean {
        val stretches = Stretches(scroll = scroll)
        return stretches.size == children.size && children.indices.all { position ->
            val child = children[position]
            stretches.startOf(child = child) == starts[position] && stretches.endOf(child = child) == ends[position]
        }
    }

    companion object {
        fun of(scroll: DocumentNode.Scroll): ScrollIndex {
            val stretches = Stretches(scroll = scroll)
            val children = (0 until stretches.size).sortedBy(selector = stretches::startOf).toIntArray()
            val ends = FloatArray(size = children.size) { stretches.endOf(child = children[it]) }
            return ScrollIndex(
                children = children,
                starts = FloatArray(size = children.size) { stretches.startOf(child = children[it]) },
                ends = ends,
                latestEnds = latestEndsOf(ends = ends),
            )
        }
    }
}

/** Where each child of [scroll] starts and ends along its axis, in dp. */
private class Stretches(scroll: DocumentNode.Scroll) {
    private val children = scroll.children
    private val horizontal = scroll.orientation == DocumentNode.Scroll.Orientation.Horizontal

    val size: Int get() = children.size

    fun startOf(child: Int): Float = if (horizontal) children[child].x else children[child].y

    fun endOf(child: Int): Float =
        startOf(child = child) + if (horizontal) children[child].width else children[child].height
}

private const val EXPECTED_NEAR_CHILDREN = 64

private class FoundChildren {
    private var children = IntArray(size = EXPECTED_NEAR_CHILDREN)
    private var count = 0

    fun add(child: Int) {
        if (count == children.size) children = children.copyOf(newSize = count * 2)
        children[count++] = child
    }

    fun inDocumentOrder(): IntArray = children.copyOf(newSize = count).apply { sort() }
}

private fun latestEndsOf(ends: FloatArray): FloatArray {
    val latest = FloatArray(size = ends.size)
    fun fill(low: Int, high: Int): Float {
        if (low == high) return Float.NEGATIVE_INFINITY
        val middle = middleOf(low = low, high = high)
        val besides = maxOf(fill(low = low, high = middle), fill(low = middle + 1, high = high))
        latest[middle] = maxOf(ends[middle], besides)
        return latest[middle]
    }
    fill(low = 0, high = ends.size)
    return latest
}

private fun middleOf(low: Int, high: Int): Int = (low + high) ushr 1
